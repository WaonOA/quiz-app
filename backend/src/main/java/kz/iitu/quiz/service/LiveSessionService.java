package kz.iitu.quiz.service;

import kz.iitu.quiz.exception.FormValidationException;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.config.WebSocketConfig;
import kz.iitu.quiz.dto.live.*;
import kz.iitu.quiz.entity.*;
import kz.iitu.quiz.exception.AccessDeniedException;
import kz.iitu.quiz.exception.LiveException;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * Live sessions: the teacher hosts, students play the same question at the same time.
 * <p>
 * The session state lives in the database; only the running question timer is kept in memory.
 * Every operation on a session runs under that session's lock, inside one transaction, and the
 * resulting WebSocket messages are sent after the commit (still under the lock, so they arrive in order).
 * Answer times are measured by the server ({@code now - questionStartedAt}); correct answers are only sent
 * in the reveal, after the question is closed.
 */
@Slf4j
@Service
public class LiveSessionService {

    static final int LEADERBOARD_SIZE = 10;
    static final int MAX_POINTS = 1000;
    /** Open answers shown (without names) on the reveal screen. */
    static final int OPEN_ANSWERS_SHOWN = 30;
    /** Network slack for answers sent in the last moment. */
    static final long ANSWER_GRACE_MS = 500;

    static final String STATE = "state";
    static final String ACK = "answer-ack";
    static final String RESULT = "result";
    static final String FINAL = "final";
    /** A player's own question and its solution in a self-paced game (otherwise they go to everyone). */
    static final String QUESTION = "question";
    static final String REVEAL = "reveal";
    static final String BOOSTS = "boosts";
    /** Extra points for the 2nd, 3rd… correct answer in a row, up to the maximum. */
    static final int STREAK_STEP = 50;
    static final int STREAK_MAX = 200;
    /** The client's countdown may end slightly earlier than the server's. */
    static final long EARLY_CLOSE_MS = 250;

    private final LiveSessionRepository sessionRepository;
    private final LiveParticipantRepository participantRepository;
    private final LiveAnswerRepository answerRepository;
    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final UserRepository userRepository;
    private final AttemptRepository attemptRepository;
    private final LiveMessenger messenger;
    private final TaskScheduler scheduler;
    private final TransactionOperations tx;
    private final Clock clock;
    private final RandomGenerator random = new SecureRandom();

    private final Map<Long, ReentrantLock> locks = new ConcurrentHashMap<>();
    private final Map<Long, ScheduledFuture<?>> timers = new ConcurrentHashMap<>();

    public LiveSessionService(LiveSessionRepository sessionRepository,
                              LiveParticipantRepository participantRepository,
                              LiveAnswerRepository answerRepository,
                              QuizRepository quizRepository,
                              QuestionRepository questionRepository,
                              UserRepository userRepository,
                              AttemptRepository attemptRepository,
                              LiveMessenger messenger,
                              @Qualifier(WebSocketConfig.LIVE_SCHEDULER) TaskScheduler scheduler,
                              TransactionOperations tx,
                              Clock clock) {
        this.sessionRepository = sessionRepository;
        this.participantRepository = participantRepository;
        this.answerRepository = answerRepository;
        this.quizRepository = quizRepository;
        this.questionRepository = questionRepository;
        this.userRepository = userRepository;
        this.attemptRepository = attemptRepository;
        this.messenger = messenger;
        this.scheduler = scheduler;
        this.tx = tx;
        this.clock = clock;
    }

    // =================================================================== HTTP side

    /** Creates a session in LOBBY (or returns the host's still-running session for this quiz). */
    public Long start(Long quizId, Long teacherId) {
        return tx.execute(status -> {
            Quiz quiz = quizRepository.findWithDetailsById(quizId)
                    .orElseThrow(() -> new NotFoundException("error.quiz.notFound"));
            QuizService.requireAuthor(quiz, teacherId);
            if (!quiz.isPublished()) {
                throw new LiveException("live.error.notPublished");
            }
            if (questionRepository.countByQuizId(quizId) == 0) {
                throw new LiveException("live.error.noQuestions");
            }
            Optional<LiveSession> running = sessionRepository
                    .findFirstByQuizIdAndHostIdAndStatusNotOrderByCreatedAtDesc(quizId, teacherId, LiveStatus.FINISHED);
            if (running.isPresent()) {
                return running.get().getId();
            }
            LiveSession session = new LiveSession(quiz, userRepository.getReferenceById(teacherId), generatePin(),
                    LocalDateTime.now(clock));
            return sessionRepository.save(session).getId();
        });
    }

    public Long findActiveSessionIdByPin(String pin) {
        String trimmed = pin == null ? "" : pin.trim();
        if (!JoinCodeGenerator.isValidFormat(trimmed)) {
            throw new NotFoundException("live.error.pinFormat");
        }
        return sessionRepository.findFirstByPinAndStatusNotOrderByCreatedAtDesc(trimmed, LiveStatus.FINISHED)
                .map(LiveSession::getId)
                .orElseThrow(() -> new NotFoundException("live.error.pinNotFound", trimmed));
    }

    /** Guests choose any name, so two players of one game must not end up with the same one. */
    public void requireFreeNickname(Long sessionId, String nickname) {
        boolean taken = participantRepository.findBySessionIdWithStudent(sessionId).stream()
                .anyMatch(p -> p.getNickname().equalsIgnoreCase(nickname.trim()));
        if (taken) {
            throw new FormValidationException("nickname", "validation.nickname.taken");
        }
    }

    public LiveSessionInfo getHostInfo(Long sessionId, Long teacherId) {
        return tx.execute(status -> {
            LiveSession session = load(sessionId);
            requireHost(session, teacherId);
            return info(session);
        });
    }

    public LiveSessionInfo getPlayerInfo(Long sessionId, Long studentId) {
        return tx.execute(status -> {
            LiveSession session = load(sessionId);
            boolean participant = participantRepository.findBySessionIdAndStudentId(sessionId, studentId).isPresent();
            if (!session.isActive() && !participant) {
                throw new LiveException("live.error.ended");
            }
            return info(session);
        });
    }

    // =================================================================== WebSocket side

    /** Student joins (or re-joins) the session. Mid-game joiners play from the next question. */
    public void join(Long sessionId, AppUserDetails user) {
        requireStudent(user);
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            boolean known = participantRepository.findBySessionIdAndStudentId(sessionId, user.getId()).isPresent();
            if (!session.isActive()) {
                if (!known) {
                    throw new LiveException("live.error.ended");
                }
                out.toUser(user.getUsername(), STATE, state(session, user)); // reload after the game: final results
                return null;
            }
            if (!known) {
                int first = session.getStatus() == LiveStatus.LOBBY ? 0 : session.getCurrentQuestionIndex() + 1;
                boolean paced = session.isSelfPaced();
                LiveParticipant joined = new LiveParticipant(session, userRepository.getReferenceById(user.getId()),
                        user.getFullName(), LocalDateTime.now(clock), paced ? 0 : first);
                if (paced) {
                    openQuestion(joined, 0);
                }
                participantRepository.save(joined);
                out.broadcast(sessionId, "lobby", lobby(sessionId));
                if (paced) {
                    out.broadcast(sessionId, "pace", pace(session, questions(session).size()));
                }
            }
            out.toUser(user.getUsername(), STATE, state(session, user));
            return null;
        });
    }

    /** Host: LOBBY → first question, for everyone at once or at each player's own pace. */
    public void startGame(Long sessionId, Long hostId, boolean selfPaced, boolean bonuses) {
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            requireHost(session, hostId);
            if (session.getStatus() != LiveStatus.LOBBY) {
                throw new LiveException("live.error.alreadyStarted");
            }
            if (participantRepository.countEligible(sessionId, 0) == 0) {
                throw new LiveException("live.error.noPlayers");
            }
            session.setBonuses(bonuses);
            if (bonuses) {
                participantRepository.findBySessionIdWithStudent(sessionId).forEach(p ->
                        out.toUser(p.getStudent().getEmail(), BOOSTS, boosts(session, p, questions(session))));
            }
            if (selfPaced) {
                startPaced(session, out);
            } else {
                startQuestion(session, 0, out);
            }
            return null;
        });
    }

    /** Host: REVEAL → next question. */
    public void next(Long sessionId, Long hostId) {
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            requireHost(session, hostId);
            if (session.getStatus() != LiveStatus.REVEAL && !onSlide(session)) {
                throw new LiveException("live.error.questionRunning");
            }
            int next = session.getCurrentQuestionIndex() + 1;
            if (next >= questions(session).size()) {
                throw new LiveException("live.error.lastQuestion");
            }
            startQuestion(session, next, out);
            return null;
        });
    }

    /** Host: close the current question now ("Skip / Reveal now"). */
    public void revealNow(Long sessionId, Long hostId) {
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            requireHost(session, hostId);
            if (session.getStatus() != LiveStatus.QUESTION || session.isSelfPaced() || onSlide(session)) {
                throw new LiveException("live.error.noQuestion");
            }
            reveal(session, out);
            return null;
        });
    }

    /** Host: finish after the last question has been revealed. */
    public void finish(Long sessionId, Long hostId) {
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            requireHost(session, hostId);
            boolean lastRevealed = (session.getStatus() == LiveStatus.REVEAL || onSlide(session))
                    && session.getCurrentQuestionIndex() == questions(session).size() - 1;
            if (!lastRevealed) {
                throw new LiveException("live.error.finishTooEarly");
            }
            finishSession(session, out);
            return null;
        });
    }

    /** Host: end the session early, in any state. */
    public void end(Long sessionId, Long hostId) {
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            requireHost(session, hostId);
            if (session.isActive()) {
                finishSession(session, out);
            }
            return null;
        });
    }

    /** Student answers the current question. Rejected after the timer, twice for the same question, or not joined. */
    public void answer(Long sessionId, AppUserDetails user, Long questionId, List<Long> optionIds,
                       List<String> texts) {
        requireStudent(user);
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            if (session.getStatus() != LiveStatus.QUESTION) {
                throw new LiveException("live.error.answersClosed");
            }
            LiveParticipant participant = participantRepository.findBySessionIdAndStudentId(sessionId, user.getId())
                    .orElseThrow(() -> new AccessDeniedException("live.error.notJoined"));
            boolean paced = session.isSelfPaced();
            List<Question> questions = questions(session);
            int index = paced ? participant.getCurrentIndex() : session.getCurrentQuestionIndex();
            if (paced && (index >= questions.size() || participant.isQuestionClosed())) {
                throw new LiveException("live.error.answersClosed");
            }
            Question question = questions.get(index);
            if (question.getType() == QuestionType.SLIDE) {
                throw new LiveException("live.error.answersClosed");
            }
            if (!question.getId().equals(questionId)) {
                throw new LiveException("live.error.staleQuestion");
            }
            if (participant.getFirstQuestionIndex() > index) {
                throw new LiveException("live.error.joinedLate");
            }
            if (answerRepository.existsByParticipantIdAndQuestionId(participant.getId(), question.getId())) {
                throw new LiveException("live.error.alreadyAnswered");
            }
            long limitMs = question.getTimeLimitSeconds() * 1000L;
            Instant started = paced ? participant.getQuestionStartedAt() : session.getQuestionStartedAt();
            long responseMs = Duration.between(started, Instant.now(clock)).toMillis();
            if (responseMs > limitMs + ANSWER_GRACE_MS) {
                throw new LiveException("live.error.timeUp");
            }
            responseMs = Math.max(0, Math.min(responseMs, limitMs));

            AnswerChecker.Given given = AnswerChecker.evaluate(question, optionIds, texts);
            if (given.isEmpty()) {
                throw new LiveException("live.error.noSelection");
            }
            int points = given.correct() ? points(responseMs, limitMs) : 0;
            if (question.getType().isGraded()) {
                participant.setStreak(given.correct() ? participant.getStreak() + 1 : 0);
            }
            if (session.isBonuses() && given.correct()) {
                boolean doubled = Objects.equals(participant.getDoubleIndex(), index);
                points = (doubled ? points * 2 : points) + streakBonus(participant.getStreak());
            }
            LiveAnswer answer = new LiveAnswer(participant, question, given.selected(), given.text(),
                    given.correct(), responseMs, points);
            answerRepository.save(answer);
            participant.setScore(participant.getScore() + points);

            out.toUser(user.getUsername(), ACK, new AnswerAck(question.getId(), "RECEIVED"));
            if (paced) {
                closeQuestion(session, participant, questions, answer, out);
                return null;
            }
            long answered = answerRepository.countForQuestion(sessionId, question.getId());
            long eligible = participantRepository.countEligible(sessionId, index);
            out.broadcast(sessionId, "progress", new ProgressMessage(question.getId(), answered, eligible));
            if (answered >= eligible) {
                reveal(session, out); // everybody answered — no need to wait for the timer
            }
            return null;
        });
    }

    /** A player uses a booster on the question they are answering; each one works once per game. */
    public void boost(Long sessionId, AppUserDetails user, Boost boost) {
        requireStudent(user);
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            LiveParticipant p = participantRepository.findBySessionIdAndStudentId(sessionId, user.getId())
                    .orElseThrow(() -> new AccessDeniedException("live.error.notJoined"));
            List<Question> questions = questions(session);
            int index = session.isSelfPaced() ? p.getCurrentIndex() : session.getCurrentQuestionIndex();
            if (session.getStatus() != LiveStatus.QUESTION || index >= questions.size() || p.isQuestionClosed()
                    || p.getFirstQuestionIndex() > index
                    || answerRepository.existsByParticipantIdAndQuestionId(p.getId(), questions.get(index).getId())) {
                throw new LiveException("live.error.answersClosed");
            }
            Question question = questions.get(index);
            boolean used = boost == Boost.DOUBLE ? p.getDoubleIndex() != null : p.getFiftyIndex() != null;
            boolean fits = boost == Boost.DOUBLE ? question.getType().isGraded()
                    : boost == Boost.FIFTY && !hidden(question, p).isEmpty();
            if (!session.isBonuses() || used || !fits) {
                throw new LiveException("live.error.boostUnavailable");
            }
            if (boost == Boost.DOUBLE) {
                p.setDoubleIndex(index);
            } else {
                p.setFiftyIndex(index);
            }
            out.toUser(user.getUsername(), BOOSTS, boosts(session, p, questions));
            return null;
        });
    }

    /** Null when the game is played without bonuses. */
    private static BoostState boosts(LiveSession session, LiveParticipant p, List<Question> questions) {
        if (!session.isBonuses()) {
            return null;
        }
        int index = session.isSelfPaced() ? p.getCurrentIndex() : session.getCurrentQuestionIndex();
        Question question = index >= 0 && index < questions.size() ? questions.get(index) : null;
        return new BoostState(p.getDoubleIndex() != null, p.getFiftyIndex() != null,
                question == null ? null : question.getId(),
                question != null && Objects.equals(p.getDoubleIndex(), index),
                question != null && Objects.equals(p.getFiftyIndex(), index) ? hidden(question, p) : List.of());
    }

    /** Half of the options, all wrong, but at least one wrong stays; the same ones every time for this player. */
    private static List<Long> hidden(Question question, LiveParticipant p) {
        if (question.getType() != QuestionType.SINGLE_CHOICE && question.getType() != QuestionType.MULTIPLE_CHOICE) {
            return List.of();
        }
        List<Long> wrong = new ArrayList<>(question.getOptions().stream()
                .filter(o -> !o.isCorrect()).map(AnswerOption::getId).toList());
        Collections.shuffle(wrong, new Random(p.getId() * 31 + question.getId()));
        int count = Math.min(question.getOptions().size() / 2, wrong.size() - 1);
        return List.copyOf(wrong.subList(0, Math.max(0, count)));
    }

    static int streakBonus(int streak) {
        return Math.max(0, Math.min((streak - 1) * STREAK_STEP, STREAK_MAX));
    }

    /**
     * Self-paced game, sent by a player: an overdue question is closed without an answer, a closed one is
     * followed by the next. Anything else (a second click on "Next") is ignored.
     */
    public void advance(Long sessionId, AppUserDetails user) {
        requireStudent(user);
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            if (!session.isSelfPaced() || session.getStatus() != LiveStatus.QUESTION) {
                throw new LiveException("live.error.noQuestion");
            }
            LiveParticipant p = participantRepository.findBySessionIdAndStudentId(sessionId, user.getId())
                    .orElseThrow(() -> new AccessDeniedException("live.error.notJoined"));
            List<Question> questions = questions(session);
            int index = p.getCurrentIndex();
            if (index >= questions.size()) {
                return null;
            }
            if (!p.isQuestionClosed() && questions.get(index).getType() != QuestionType.SLIDE) {
                long elapsed = Duration.between(p.getQuestionStartedAt(), Instant.now(clock)).toMillis();
                if (elapsed >= questions.get(index).getTimeLimitSeconds() * 1000L - EARLY_CLOSE_MS) {
                    closeQuestion(session, p, questions, null, out);
                }
                return null;
            }
            openQuestion(p, index + 1);
            if (index + 1 < questions.size()) {
                out.toUser(user.getUsername(), QUESTION, questionMessage(sessionId, questions.get(index + 1),
                        index + 1, questions.size(), p.getQuestionStartedAt()));
            } else {
                out.toUser(user.getUsername(), STATE, state(session, user));
            }
            return null;
        });
    }

    /** A player left the game page; the host gets the list of those who did. Not counted in the lobby or after the game. */
    public void leftPage(Long sessionId, AppUserDetails user) {
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            if (!session.isActive() || session.getStatus() == LiveStatus.LOBBY) {
                return null;
            }
            LiveParticipant p = participantRepository.findBySessionIdAndStudentId(sessionId, user.getId()).orElse(null);
            if (p == null) {
                return null;
            }
            p.setLeftPageCount(p.getLeftPageCount() + 1);
            out.broadcast(sessionId, "away", away(sessionId));
            return null;
        });
    }

    private AwayMessage away(Long sessionId) {
        return new AwayMessage(participantRepository.findBySessionIdWithStudent(sessionId).stream()
                .filter(p -> p.getLeftPageCount() > 0)
                .sorted(Comparator.comparingInt(LiveParticipant::getLeftPageCount).reversed()
                        .thenComparing(LiveParticipant::getNickname))
                .map(p -> new AwayMessage.Entry(p.getId(), p.getNickname(), p.getLeftPageCount()))
                .toList());
    }

    /** Sends the caller a full snapshot of the session (page reload, reconnect). */
    public void sync(Long sessionId, AppUserDetails user) {
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            boolean host = Objects.equals(session.getHost().getId(), user.getId());
            if (!host) {
                requireStudent(user);
                boolean participant = participantRepository
                        .findBySessionIdAndStudentId(sessionId, user.getId()).isPresent();
                if (!participant && !session.isActive()) {
                    throw new LiveException("live.error.ended");
                }
            }
            // The in-memory timer is lost if the server restarted: close an overdue question now.
            if (session.getStatus() == LiveStatus.QUESTION && !session.isSelfPaced() && !onSlide(session)
                    && isOverdue(session)) {
                reveal(session, out);
            }
            out.toUser(user.getUsername(), STATE, state(session, user));
            return null;
        });
    }

    // =================================================================== state transitions

    private void startQuestion(LiveSession session, int index, Outbox out) {
        List<Question> questions = questions(session);
        Question question = questions.get(index);
        Instant started = Instant.now(clock);
        session.setStatus(LiveStatus.QUESTION);
        session.setCurrentQuestionIndex(index);
        session.setQuestionStartedAt(started);

        Long id = session.getId();
        out.broadcast(id, "question", questionMessage(id, question, index, questions.size(), started));
        out.broadcast(id, "progress", new ProgressMessage(question.getId(), 0, participantRepository.countEligible(id, index)));
        if (question.getType() == QuestionType.SLIDE) {
            out.after(() -> cancelTimer(id)); // the host moves on when everyone has read it
            return;
        }
        Instant closeAt = started.plusMillis(question.getTimeLimitSeconds() * 1000L + ANSWER_GRACE_MS);
        out.after(() -> scheduleReveal(id, index, closeAt));
    }

    /** The host is showing a slide: nothing to answer or reveal. */
    private boolean onSlide(LiveSession session) {
        return session.getStatus() == LiveStatus.QUESTION && !session.isSelfPaced()
                && questions(session).get(session.getCurrentQuestionIndex()).getType() == QuestionType.SLIDE;
    }

    private void startPaced(LiveSession session, Outbox out) {
        List<Question> questions = questions(session);
        session.setSelfPaced(true);
        session.setStatus(LiveStatus.QUESTION);
        session.setCurrentQuestionIndex(0);
        session.setQuestionStartedAt(Instant.now(clock));
        for (LiveParticipant p : participantRepository.findBySessionIdWithStudent(session.getId())) {
            openQuestion(p, 0);
            out.toUser(p.getStudent().getEmail(), QUESTION, questionMessage(session.getId(), questions.get(0), 0,
                    questions.size(), p.getQuestionStartedAt()));
        }
        out.broadcast(session.getId(), "pace", pace(session, questions.size()));
    }

    private void openQuestion(LiveParticipant p, int index) {
        p.setCurrentIndex(index);
        p.setQuestionStartedAt(Instant.now(clock));
        p.setQuestionClosed(false);
    }

    /** Self-paced game: shows the player the solution of their question; {@code answer} is null on a timeout. */
    private void closeQuestion(LiveSession session, LiveParticipant p, List<Question> questions, LiveAnswer answer,
                               Outbox out) {
        int index = p.getCurrentIndex();
        Question question = questions.get(index);
        p.setQuestionClosed(true);
        if (answer == null && question.getType().isGraded()) {
            p.setStreak(0);
        }
        List<LiveParticipant> ranked = rank(participantRepository.findBySessionIdWithStudent(session.getId()));
        String username = p.getStudent().getEmail();
        out.toUser(username, REVEAL, revealMessage(question, index, questions.size(),
                answer == null ? List.of() : List.of(answer), ranked));
        out.toUser(username, RESULT, personalResult(question, index, p, answer, place(ranked, p), ranked.size()));
        out.broadcast(session.getId(), "pace", pace(session, questions.size()));
    }

    private static int place(List<LiveParticipant> ranked, LiveParticipant p) {
        for (int i = 0; i < ranked.size(); i++) {
            if (ranked.get(i).getId().equals(p.getId())) {
                return i + 1;
            }
        }
        return 0;
    }

    private void reveal(LiveSession session, Outbox out) {
        List<Question> questions = questions(session);
        int index = session.getCurrentQuestionIndex();
        Question question = questions.get(index);
        Long id = session.getId();

        List<LiveParticipant> ranked = rank(participantRepository.findBySessionIdWithStudent(id));
        for (int i = 0; i < ranked.size(); i++) {
            LiveParticipant p = ranked.get(i);
            p.setPreviousRank(p.getCurrentRank());
            p.setCurrentRank(i + 1);
        }
        session.setStatus(LiveStatus.REVEAL);

        List<LiveAnswer> answers = answerRepository.findForQuestion(id, question.getId());
        out.broadcast(id, "reveal", revealMessage(question, index, questions.size(), answers, ranked));
        Map<Long, LiveAnswer> byParticipant = answers.stream()
                .collect(Collectors.toMap(a -> a.getParticipant().getId(), a -> a, (a, b) -> a));
        for (LiveParticipant p : ranked) {
            if (question.getType().isGraded() && !byParticipant.containsKey(p.getId())) {
                p.setStreak(0);
            }
            out.toUser(p.getStudent().getEmail(), RESULT,
                    personalResult(question, index, p, byParticipant.get(p.getId()), p.getCurrentRank(), ranked.size()));
        }
        out.after(() -> cancelTimer(id));
    }

    private void finishSession(LiveSession session, Outbox out) {
        Long id = session.getId();
        List<Question> questions = questions(session);
        // At one's own pace the whole quiz counts, however far the player got.
        int lastShown = session.isSelfPaced() ? questions.size() - 1 : session.getCurrentQuestionIndex();
        List<LiveParticipant> ranked = rank(participantRepository.findBySessionIdWithStudent(id));
        Map<Long, Map<Long, LiveAnswer>> answers = new HashMap<>();
        for (LiveAnswer a : answerRepository.findAllInSession(id)) {
            answers.computeIfAbsent(a.getParticipant().getId(), k -> new HashMap<>()).put(a.getQuestion().getId(), a);
        }
        for (int i = 0; i < ranked.size(); i++) {
            LiveParticipant p = ranked.get(i);
            p.setPreviousRank(p.getCurrentRank());
            p.setCurrentRank(i + 1);
            saveAttempt(session, p, questions, lastShown, answers.getOrDefault(p.getId(), Map.of()));
        }
        session.setStatus(LiveStatus.FINISHED);
        session.setFinishedAt(LocalDateTime.now(clock));

        out.broadcast(id, "finished", new FinishedMessage(entries(ranked, Integer.MAX_VALUE)));
        for (LiveParticipant p : ranked) {
            out.toUser(p.getStudent().getEmail(), FINAL, new PersonalFinal(p.getCurrentRank(), p.getScore(), ranked.size()));
        }
        out.after(() -> cancelTimer(id));
    }

    /** Stores the participant's game as a regular completed Attempt (shown in My Attempts and Statistics). */
    private void saveAttempt(LiveSession session, LiveParticipant p, List<Question> questions, int lastShown,
                             Map<Long, LiveAnswer> answers) {
        int from = p.getFirstQuestionIndex();
        int to = Math.min(lastShown, questions.size() - 1);
        if (to < from) {
            return; // the participant never saw a question
        }
        Attempt attempt = new Attempt(session.getQuiz(), p.getStudent(), p.getJoinedAt());
        attempt.setLive(true);
        attempt.setLeftPageCount(p.getLeftPageCount());
        int correct = 0;
        long spentMs = 0;
        for (int i = from; i <= to; i++) {
            Question q = questions.get(i);
            if (q.getType() == QuestionType.SLIDE) {
                continue;
            }
            LiveAnswer a = answers.get(q.getId());
            if (a != null) {
                attempt.addAnswer(new AttemptAnswer(q, a.getSelectedOptions(), a.getTextAnswer(), a.isCorrect()));
                correct += a.isCorrect() ? 1 : 0;
                spentMs += a.getResponseTimeMs();
            } else {
                attempt.addAnswer(new AttemptAnswer(q, Set.of(), null, false));
                boolean seen = !session.isSelfPaced() || i <= p.getCurrentIndex();
                spentMs += seen ? q.getTimeLimitSeconds() * 1000L : 0;
            }
        }
        int total = (int) questions.subList(from, to + 1).stream().filter(q -> q.getType().isGraded()).count();
        attempt.setCorrectCount(correct);
        attempt.setIncorrectCount(total - correct);
        attempt.setScorePercent(AttemptService.finalScore(correct, total));
        attempt.setTimeSpentSeconds(Math.round(spentMs / 1000.0));
        attempt.setFinishedAt(LocalDateTime.now(clock));
        attempt.setCompleted(true);
        attemptRepository.save(attempt);
    }

    // =================================================================== timers

    private void scheduleReveal(Long sessionId, int index, Instant at) {
        cancelTimer(sessionId);
        timers.put(sessionId, scheduler.schedule(() -> onTimeUp(sessionId, index), at));
    }

    private void onTimeUp(Long sessionId, int index) {
        try {
            locked(sessionId, out -> {
                LiveSession session = load(sessionId);
                if (session.getStatus() == LiveStatus.QUESTION && session.getCurrentQuestionIndex() == index) {
                    reveal(session, out);
                }
                return null;
            });
        } catch (RuntimeException e) {
            log.warn("Live session {}: auto-reveal failed: {}", sessionId, e.getMessage());
        }
    }

    private void cancelTimer(Long sessionId) {
        ScheduledFuture<?> timer = timers.remove(sessionId);
        if (timer != null) {
            timer.cancel(false);
        }
    }

    private boolean isOverdue(LiveSession session) {
        Question question = questions(session).get(session.getCurrentQuestionIndex());
        long elapsed = Duration.between(session.getQuestionStartedAt(), Instant.now(clock)).toMillis();
        return elapsed > question.getTimeLimitSeconds() * 1000L + ANSWER_GRACE_MS;
    }

    // =================================================================== scoring & ranking

    /** Correct answer: 1000 for an instant answer down to 500 at the very end of the timer. */
    public static int points(long responseMs, long limitMs) {
        if (limitMs <= 0) {
            return MAX_POINTS;
        }
        double ratio = Math.max(0, Math.min(1, (double) responseMs / limitMs));
        return (int) Math.round(MAX_POINTS * (1 - 0.5 * ratio));
    }

    /** Highest score first; ties go to whoever joined first. */
    public static List<LiveParticipant> rank(Collection<LiveParticipant> participants) {
        return participants.stream()
                .sorted(Comparator.comparingInt(LiveParticipant::getScore).reversed()
                        .thenComparing(LiveParticipant::getJoinedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(LiveParticipant::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private static List<LeaderboardEntry> entries(List<LiveParticipant> ranked, int limit) {
        List<LeaderboardEntry> entries = new ArrayList<>();
        for (int i = 0; i < ranked.size() && i < limit; i++) {
            LiveParticipant p = ranked.get(i);
            int place = i + 1;
            int change = p.getPreviousRank() == 0 ? 0 : p.getPreviousRank() - place;
            entries.add(new LeaderboardEntry(p.getId(), place, p.getNickname(), p.getStudent().getAvatar(),
                    p.getScore(), change));
        }
        return entries;
    }

    // =================================================================== messages

    private LiveState state(LiveSession session, AppUserDetails user) {
        boolean host = Objects.equals(session.getHost().getId(), user.getId());
        LiveParticipant me = host ? null
                : participantRepository.findBySessionIdAndStudentId(session.getId(), user.getId()).orElse(null);
        List<Question> questions = questions(session);
        if (session.isSelfPaced() && session.getStatus() == LiveStatus.QUESTION && (host || me != null)) {
            return pacedState(session, me, questions);
        }
        int index = session.getCurrentQuestionIndex();
        LiveStatus status = session.getStatus();

        QuestionMessage question = null;
        ProgressMessage progress = null;
        RevealMessage reveal = null;
        PersonalResult personal = null;
        boolean eligible = false;
        boolean answered = false;
        if ((status == LiveStatus.QUESTION || status == LiveStatus.REVEAL) && index >= 0 && index < questions.size()) {
            Question q = questions.get(index);
            question = questionMessage(session.getId(), q, index, questions.size(),
                    session.getQuestionStartedAt());
            eligible = me != null && me.getFirstQuestionIndex() <= index;
            answered = me != null && answerRepository.existsByParticipantIdAndQuestionId(me.getId(), q.getId());
            if (host) {
                progress = new ProgressMessage(q.getId(), answerRepository.countForQuestion(session.getId(), q.getId()),
                        participantRepository.countEligible(session.getId(), index));
            }
            if (status == LiveStatus.REVEAL) {
                List<LiveParticipant> ranked = rank(participantRepository.findBySessionIdWithStudent(session.getId()));
                List<LiveAnswer> answers = answerRepository.findForQuestion(session.getId(), q.getId());
                reveal = revealMessage(q, index, questions.size(), answers, ranked);
                if (me != null) {
                    LiveAnswer mine = answers.stream()
                            .filter(a -> a.getParticipant().getId().equals(me.getId())).findFirst().orElse(null);
                    personal = personalResult(q, index, me, mine, me.getCurrentRank(), ranked.size());
                }
            }
        }
        FinishedMessage finished = null;
        PersonalFinal personalFinal = null;
        if (status == LiveStatus.FINISHED) {
            List<LiveParticipant> ranked = rank(participantRepository.findBySessionIdWithStudent(session.getId()));
            finished = new FinishedMessage(entries(ranked, Integer.MAX_VALUE));
            if (me != null) {
                personalFinal = new PersonalFinal(me.getCurrentRank(), me.getScore(), ranked.size());
            }
        }
        return new LiveState(host ? "HOST" : "PLAYER", status.name(), session.getId(), session.getQuiz().getTitle(),
                session.getPin(), questions.size(), index, me != null, lobby(session.getId()), question, eligible,
                answered, progress, reveal, personal, finished, personalFinal, session.isSelfPaced(), null,
                me == null ? null : boosts(session, me, questions), host ? away(session.getId()) : null);
    }

    /** A running self-paced game; {@code me} is null for the host. */
    private LiveState pacedState(LiveSession session, LiveParticipant me, List<Question> questions) {
        Long id = session.getId();
        int total = questions.size();
        int index = me == null ? 0 : me.getCurrentIndex();
        String status = "PACE";
        QuestionMessage question = null;
        RevealMessage reveal = null;
        PersonalResult personal = null;
        PersonalFinal personalFinal = null;
        if (me != null) {
            List<LiveParticipant> ranked = rank(participantRepository.findBySessionIdWithStudent(id));
            int place = place(ranked, me);
            if (index >= total) {
                status = "DONE";
                personalFinal = new PersonalFinal(place, me.getScore(), ranked.size());
            } else {
                Question q = questions.get(index);
                question = questionMessage(id, q, index, total, me.getQuestionStartedAt());
                status = me.isQuestionClosed() ? "REVEAL" : "QUESTION";
                if (me.isQuestionClosed()) {
                    List<LiveAnswer> mine = answerRepository.findForQuestion(id, q.getId()).stream()
                            .filter(a -> a.getParticipant().getId().equals(me.getId())).toList();
                    reveal = revealMessage(q, index, total, mine, ranked);
                    personal = personalResult(q, index, me, mine.isEmpty() ? null : mine.get(0), place, ranked.size());
                }
            }
        }
        return new LiveState(me == null ? "HOST" : "PLAYER", status, id, session.getQuiz().getTitle(), session.getPin(),
                total, index, me != null, lobby(id), question, me != null, me != null && me.isQuestionClosed(), null,
                reveal, personal, null, personalFinal, true, me == null ? pace(session, total) : null,
                me == null ? null : boosts(session, me, questions), me == null ? away(id) : null);
    }

    private PaceMessage pace(LiveSession session, int total) {
        List<LiveParticipant> ranked = rank(participantRepository.findBySessionIdWithStudent(session.getId()));
        List<PaceMessage.Entry> entries = new ArrayList<>();
        for (LiveParticipant p : ranked) {
            int passed = Math.min(total, p.getCurrentIndex() + (p.isQuestionClosed() ? 1 : 0));
            entries.add(new PaceMessage.Entry(p.getId(), entries.size() + 1, p.getNickname(),
                    p.getStudent().getAvatar(), p.getScore(), passed));
        }
        int finished = (int) entries.stream().filter(e -> e.passed() >= total).count();
        return new PaceMessage(total, finished, entries);
    }

    private LobbyMessage lobby(Long sessionId) {
        List<ParticipantDto> participants = participantRepository.findBySessionIdWithStudent(sessionId).stream()
                .map(p -> new ParticipantDto(p.getId(), p.getNickname(), p.getStudent().getAvatar()))
                .toList();
        return new LobbyMessage(participants.size(), participants);
    }

    private QuestionMessage questionMessage(Long sessionId, Question q, int index, int total, Instant startedAt) {
        QuestionPresenter.Shown shown = QuestionPresenter.show(q, false, sessionId * 31 + q.getId());
        List<OptionDto> options = shown.options().stream()
                .map(o -> new OptionDto(o.id(), o.letter(), o.text()))
                .toList();
        long start = startedAt == null ? 0 : startedAt.toEpochMilli();
        return new QuestionMessage(q.getId(), index, total, q.getText(), QuestionPresenter.body(q), q.getType().name(),
                q.getImageUrl(), options, shown.matches(), q.getTimeLimitSeconds(), start, Instant.now(clock).toEpochMilli());
    }

    private RevealMessage revealMessage(Question q, int index, int total, List<LiveAnswer> answers,
                                        List<LiveParticipant> ranked) {
        List<AnswerOption> choices = q.getType().isChoice() ? q.getOptions() : List.of();
        List<String> openAnswers = q.getType() != QuestionType.OPEN ? List.of()
                : answers.stream().map(LiveAnswer::getTextAnswer).limit(OPEN_ANSWERS_SHOWN).toList();
        long correctCount = answers.stream().filter(LiveAnswer::isCorrect).count();
        List<Long> correct = choices.stream().filter(AnswerOption::isCorrect).map(AnswerOption::getId).toList();
        List<OptionCount> distribution = choices.stream()
                .map(o -> new OptionCount(o.getId(), answers.stream()
                        .filter(a -> a.getSelectedOptions().stream().anyMatch(s -> s.getId().equals(o.getId())))
                        .count()))
                .toList();
        return new RevealMessage(q.getId(), index, total, index == total - 1, correct,
                QuestionPresenter.solution(q), openAnswers, correctCount, distribution, answers.size(),
                entries(ranked, LEADERBOARD_SIZE));
    }

    private PersonalResult personalResult(Question q, int index, LiveParticipant p, LiveAnswer answer,
                                          int place, int participants) {
        return new PersonalResult(q.getId(), p.getFirstQuestionIndex() <= index, answer != null, q.getType().isGraded(),
                answer != null && answer.isCorrect(), answer == null ? 0 : answer.getPointsAwarded(),
                p.getScore(), place, participants, p.getStreak());
    }

    private LiveSessionInfo info(LiveSession session) {
        return new LiveSessionInfo(session.getId(), session.getPin(), session.getQuiz().getId(),
                session.getQuiz().getTitle(), (int) questionRepository.countByQuizId(session.getQuiz().getId()),
                session.getStatus().name());
    }

    // =================================================================== helpers

    private LiveSession load(Long sessionId) {
        return sessionRepository.findWithDetailsById(sessionId)
                .orElseThrow(() -> new NotFoundException("live.error.notFound"));
    }

    private List<Question> questions(LiveSession session) {
        return questionRepository.findWithOptionsByQuizId(session.getQuiz().getId());
    }

    private static void requireHost(LiveSession session, Long userId) {
        if (!Objects.equals(session.getHost().getId(), userId)) {
            throw new AccessDeniedException("live.error.notHost");
        }
    }

    private static void requireStudent(AppUserDetails user) {
        if (user == null || user.getRole() != Role.STUDENT) {
            throw new AccessDeniedException("live.error.studentsOnly");
        }
    }

    String generatePin() {
        for (int i = 0; i < 50; i++) {
            String pin = String.format("%06d", random.nextInt(1_000_000));
            if (!sessionRepository.existsByPinAndStatusNot(pin, LiveStatus.FINISHED)) {
                return pin;
            }
        }
        throw new IllegalStateException("Could not generate a unique PIN");
    }

    private <T> T locked(Long sessionId, Function<Outbox, T> work) {
        ReentrantLock lock = locks.computeIfAbsent(sessionId, k -> new ReentrantLock());
        lock.lock();
        try {
            Outbox outbox = new Outbox();
            T result = tx.execute(status -> work.apply(outbox));
            outbox.flush();
            return result;
        } finally {
            lock.unlock();
        }
    }

    /** Messages and side effects collected during a transaction and executed after it commits. */
    private final class Outbox {

        private final List<Runnable> actions = new ArrayList<>();

        void broadcast(Long sessionId, String topic, Object payload) {
            actions.add(() -> messenger.broadcast(sessionId, topic, payload));
        }

        void toUser(String username, String queue, Object payload) {
            actions.add(() -> messenger.toUser(username, queue, payload));
        }

        void after(Runnable action) {
            actions.add(action);
        }

        void flush() {
            for (Runnable action : actions) {
                try {
                    action.run();
                } catch (RuntimeException e) {
                    log.warn("Live message could not be delivered: {}", e.getMessage());
                }
            }
        }
    }
}
