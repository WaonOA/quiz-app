package kz.iitu.quiz.service;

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
                participantRepository.save(new LiveParticipant(session, userRepository.getReferenceById(user.getId()),
                        user.getFullName(), LocalDateTime.now(clock), first));
                out.broadcast(sessionId, "lobby", lobby(sessionId));
            }
            out.toUser(user.getUsername(), STATE, state(session, user));
            return null;
        });
    }

    /** Host: LOBBY → first question. */
    public void startGame(Long sessionId, Long hostId) {
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            requireHost(session, hostId);
            if (session.getStatus() != LiveStatus.LOBBY) {
                throw new LiveException("live.error.alreadyStarted");
            }
            if (participantRepository.countEligible(sessionId, 0) == 0) {
                throw new LiveException("live.error.noPlayers");
            }
            startQuestion(session, 0, out);
            return null;
        });
    }

    /** Host: REVEAL → next question. */
    public void next(Long sessionId, Long hostId) {
        locked(sessionId, out -> {
            LiveSession session = load(sessionId);
            requireHost(session, hostId);
            if (session.getStatus() != LiveStatus.REVEAL) {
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
            if (session.getStatus() != LiveStatus.QUESTION) {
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
            boolean lastRevealed = session.getStatus() == LiveStatus.REVEAL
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
            int index = session.getCurrentQuestionIndex();
            Question question = questions(session).get(index);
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
            long responseMs = Duration.between(session.getQuestionStartedAt(), Instant.now(clock)).toMillis();
            if (responseMs > limitMs + ANSWER_GRACE_MS) {
                throw new LiveException("live.error.timeUp");
            }
            responseMs = Math.max(0, Math.min(responseMs, limitMs));

            AnswerChecker.Given given = AnswerChecker.evaluate(question, optionIds, texts);
            if (given.isEmpty()) {
                throw new LiveException("live.error.noSelection");
            }
            int points = given.correct() ? points(responseMs, limitMs) : 0;
            answerRepository.save(new LiveAnswer(participant, question, given.selected(), given.text(),
                    given.correct(), responseMs, points));
            participant.setScore(participant.getScore() + points);

            out.toUser(user.getUsername(), ACK, new AnswerAck(question.getId(), "RECEIVED"));
            long answered = answerRepository.countForQuestion(sessionId, question.getId());
            long eligible = participantRepository.countEligible(sessionId, index);
            out.broadcast(sessionId, "progress", new ProgressMessage(question.getId(), answered, eligible));
            if (answered >= eligible) {
                reveal(session, out); // everybody answered — no need to wait for the timer
            }
            return null;
        });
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
            if (session.getStatus() == LiveStatus.QUESTION && isOverdue(session)) {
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
        Instant closeAt = started.plusMillis(question.getTimeLimitSeconds() * 1000L + ANSWER_GRACE_MS);
        out.after(() -> scheduleReveal(id, index, closeAt));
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
            out.toUser(p.getStudent().getEmail(), RESULT,
                    personalResult(question, index, p, byParticipant.get(p.getId()), ranked.size()));
        }
        out.after(() -> cancelTimer(id));
    }

    private void finishSession(LiveSession session, Outbox out) {
        Long id = session.getId();
        List<Question> questions = questions(session);
        int lastShown = session.getCurrentQuestionIndex();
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
        int correct = 0;
        long spentMs = 0;
        for (int i = from; i <= to; i++) {
            Question q = questions.get(i);
            LiveAnswer a = answers.get(q.getId());
            if (a != null) {
                attempt.addAnswer(new AttemptAnswer(q, a.getSelectedOptions(), a.getTextAnswer(), a.isCorrect()));
                correct += a.isCorrect() ? 1 : 0;
                spentMs += a.getResponseTimeMs();
            } else {
                attempt.addAnswer(new AttemptAnswer(q, Set.of(), null, false));
                spentMs += q.getTimeLimitSeconds() * 1000L;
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
            entries.add(new LeaderboardEntry(p.getId(), place, p.getNickname(), p.getScore(), change));
        }
        return entries;
    }

    // =================================================================== messages

    private LiveState state(LiveSession session, AppUserDetails user) {
        boolean host = Objects.equals(session.getHost().getId(), user.getId());
        LiveParticipant me = host ? null
                : participantRepository.findBySessionIdAndStudentId(session.getId(), user.getId()).orElse(null);
        List<Question> questions = questions(session);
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
                    personal = personalResult(q, index, me, mine, ranked.size());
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
                answered, progress, reveal, personal, finished, personalFinal);
    }

    private LobbyMessage lobby(Long sessionId) {
        List<ParticipantDto> participants = participantRepository.findBySessionIdWithStudent(sessionId).stream()
                .map(p -> new ParticipantDto(p.getId(), p.getNickname()))
                .toList();
        return new LobbyMessage(participants.size(), participants);
    }

    private QuestionMessage questionMessage(Long sessionId, Question q, int index, int total, Instant startedAt) {
        QuestionPresenter.Shown shown = QuestionPresenter.show(q, false, sessionId * 31 + q.getId());
        List<OptionDto> options = shown.options().stream()
                .map(o -> new OptionDto(o.id(), o.letter(), o.text()))
                .toList();
        long start = startedAt == null ? 0 : startedAt.toEpochMilli();
        return new QuestionMessage(q.getId(), index, total, q.getText(), q.getType().name(),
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

    private PersonalResult personalResult(Question q, int index, LiveParticipant p, LiveAnswer answer, int participants) {
        return new PersonalResult(q.getId(), p.getFirstQuestionIndex() <= index, answer != null, q.getType().isGraded(),
                answer != null && answer.isCorrect(), answer == null ? 0 : answer.getPointsAwarded(),
                p.getScore(), p.getCurrentRank(), participants);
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
