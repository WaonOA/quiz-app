package kz.iitu.quiz.service;

import kz.iitu.quiz.dto.*;
import kz.iitu.quiz.entity.*;
import kz.iitu.quiz.exception.AccessDeniedException;
import kz.iitu.quiz.exception.ConflictException;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Quiz taking: one question at a time, state persisted in Attempt/AttemptAnswer,
 * answers checked on the server only.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AttemptService {

    /** Network/render slack added to each question's time limit when validating a submitted answer. */
    static final int GRACE_SECONDS = 3;

    private final AttemptRepository attemptRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final UserRepository userRepository;
    private final AssignmentRepository assignmentRepository;
    private final Clock clock;

    // ---------------------------------------------------------------- taking

    /**
     * Resumes the student's in-progress attempt or starts a new one, and returns the question to show.
     *
     * @param code join code; required for a first attempt at a private quiz
     */
    public TakeState take(Long quizId, Long studentId, String code) {
        Quiz quiz = quizRepository.findById(quizId).orElseThrow(() -> new NotFoundException("error.quiz.notFound"));
        if (!quiz.isPublished()) {
            throw new NotFoundException("error.quiz.notPublished");
        }
        Attempt attempt = attemptRepository
                .findFirstByQuizIdAndStudentIdAndFinishedAtIsNullOrderByStartedAtDesc(quizId, studentId)
                .orElse(null);
        List<Question> questions = questionRepository.findWithOptionsByQuizId(quizId);
        if (attempt == null) {
            requireAccess(quiz, studentId, code);
            if (questions.isEmpty()) {
                throw new ConflictException("error.quiz.noQuestions");
            }
            Integer max = quiz.getMaxAttempts();
            if (max != null && attemptRepository.countByQuizIdAndStudentIdAndLiveFalse(quizId, studentId) >= max) {
                throw new ConflictException("error.quiz.noAttemptsLeft", max);
            }
            attempt = attemptRepository.save(new Attempt(quiz, userRepository.getReferenceById(studentId), now()));
        }
        return nextState(attempt, quiz, questionOrder(quiz, questions, attempt.getId()));
    }

    private void requireAccess(Quiz quiz, Long studentId, String code) {
        boolean allowed = quiz.isPublicQuiz()
                || Objects.equals(quiz.getJoinCode(), code)
                || attemptRepository.existsByQuizIdAndStudentId(quiz.getId(), studentId)
                || assignmentRepository.isOpenFor(quiz.getId(), studentId, now());
        if (!allowed) {
            throw new AccessDeniedException("error.quiz.private");
        }
    }

    /**
     * Flashcards: the graded questions with their answers. For a student only if the author allows it, because
     * the answers are open; the author always sees them.
     */
    @Transactional(readOnly = true)
    public FlashcardsDto flashcards(Long quizId, Long userId) {
        Quiz quiz = quizRepository.findById(quizId).orElseThrow(() -> new NotFoundException("error.quiz.notFound"));
        if (!Objects.equals(quiz.getAuthor().getId(), userId)) {
            if (!quiz.isPublished()) {
                throw new NotFoundException("error.quiz.notPublished");
            }
            if (!quiz.isFlashcards()) {
                throw new AccessDeniedException("error.quiz.noCards");
            }
            requireAccess(quiz, userId, null);
        }
        List<FlashcardsDto.Card> cards = questionRepository.findWithOptionsByQuizId(quizId).stream()
                .filter(q -> q.getType().isGraded())
                .map(q -> new FlashcardsDto.Card(q.getId(), q.getType(), q.getText(), q.getImageUrl(),
                        q.getType().isChoice() ? q.getOptions().stream().filter(AnswerOption::isCorrect)
                                .map(AttemptService::view).toList() : List.of(),
                        QuestionPresenter.solution(q), q.getExplanation()))
                .toList();
        return new FlashcardsDto(quizId, quiz.getTitle(), cards);
    }

    /** Records the answer to the current question (or an empty answer if the time ran out). */
    public SubmitResult submitAnswer(Long quizId, Long attemptId, Long studentId, Long questionId,
                                     Collection<Long> optionIds, List<String> texts) {
        Attempt attempt = loadOwnAttempt(attemptId, studentId);
        if (!Objects.equals(attempt.getQuiz().getId(), quizId)) {
            throw new NotFoundException("error.attempt.notFound");
        }
        if (!attempt.isInProgress()) {
            return new SubmitResult(attempt.getId(), quizId, true);
        }

        List<Question> questions = questionOrder(attempt.getQuiz(),
                questionRepository.findWithOptionsByQuizId(quizId), attempt.getId());
        Set<Long> answered = new HashSet<>(attemptAnswerRepository.findAnsweredQuestionIds(attempt.getId()));
        Question current = firstUnanswered(questions, answered);

        // A stale submit (e.g. browser back + resend) for a question that isn't current is ignored.
        if (current != null && current.getId().equals(questionId)) {
            record(attempt, current, isExpired(attempt, current)
                    ? AnswerChecker.Given.NOTHING
                    : AnswerChecker.evaluate(current, optionIds, texts));
            answered.add(current.getId());
            attempt.setCurrentQuestionStartedAt(now());
            current = firstUnanswered(questions, answered);
        }
        if (current == null) {
            finish(attempt, questions);
        }
        return new SubmitResult(attempt.getId(), quizId, !attempt.isInProgress());
    }

    /** "Exit quiz": the attempt stays incomplete (counts as started, not completed). */
    /** The student left the page during the attempt; after its end nothing changes. Returns the count. */
    public int leftPage(Long attemptId, Long studentId) {
        loadOwnAttempt(attemptId, studentId);
        attemptRepository.countLeftPage(attemptId);
        return attemptRepository.leftPageCount(attemptId);
    }

    public Long exit(Long attemptId, Long studentId) {
        Attempt attempt = loadOwnAttempt(attemptId, studentId);
        if (attempt.isInProgress()) {
            LocalDateTime now = now();
            attempt.setFinishedAt(now);
            attempt.setTimeSpentSeconds(Duration.between(attempt.getStartedAt(), now).toSeconds());
            attempt.setCompleted(false);
        }
        return attempt.getQuiz().getId();
    }

    private TakeState nextState(Attempt attempt, Quiz quiz, List<Question> questions) {
        Set<Long> answered = new HashSet<>(attemptAnswerRepository.findAnsweredQuestionIds(attempt.getId()));
        Question current = firstUnanswered(questions, answered);

        // Question timed out while the student was away (closed tab etc.): count it as unanswered.
        while (current != null && isExpired(attempt, current)) {
            record(attempt, current, AnswerChecker.Given.NOTHING);
            answered.add(current.getId());
            attempt.setCurrentQuestionStartedAt(now());
            current = firstUnanswered(questions, answered);
        }
        if (current == null) {
            finish(attempt, questions);
            return TakeState.finished(attempt.getId());
        }

        long elapsed = Duration.between(attempt.getCurrentQuestionStartedAt(), now()).toSeconds();
        long remaining = Math.max(0, current.getTimeLimitSeconds() - elapsed);
        QuestionPresenter.Shown shown = QuestionPresenter.show(current, quiz.isShuffleQuestions(),
                attempt.getId() * 31 + current.getId());
        return TakeState.question(new TakeQuestionDto(attempt.getId(), quiz.getId(), quiz.getTitle(),
                current.getId(), answered.size() + 1, questions.size(), current.getType(), current.getText(),
                QuestionPresenter.body(current),
                current.getImageUrl(), shown.options(), shown.matches(), current.getTimeLimitSeconds(), remaining));
    }

    private void record(Attempt attempt, Question question, AnswerChecker.Given given) {
        AttemptAnswer answer = new AttemptAnswer(question, given.selected(), given.text(), given.correct());
        answer.setAttempt(attempt);
        attemptAnswerRepository.save(answer);
    }

    private void finish(Attempt attempt, List<Question> questions) {
        int graded = (int) questions.stream().filter(q -> q.getType().isGraded()).count();
        List<AttemptAnswer> answers = attemptAnswerRepository.findByAttemptIdWithDetails(attempt.getId());
        int correct = (int) answers.stream().filter(AttemptAnswer::isCorrect).count();
        LocalDateTime now = now();
        attempt.setCorrectCount(correct);
        attempt.setIncorrectCount(graded - correct);
        attempt.setScorePercent(finalScore(correct, graded));
        attempt.setFinishedAt(now);
        attempt.setTimeSpentSeconds(Duration.between(attempt.getStartedAt(), now).toSeconds());
        attempt.setCompleted(true);
    }

    /** correct / total × 100, rounded to an integer. */
    public static int scorePercent(int correct, int total) {
        if (total <= 0) {
            return 0;
        }
        return (int) Math.round(correct * 100.0 / total);
    }

    /** Score of a finished attempt: 100 when nothing in it is graded (only polls and open answers). */
    static int finalScore(int correct, int graded) {
        return graded == 0 ? 100 : scorePercent(correct, graded);
    }

    private boolean isExpired(Attempt attempt, Question question) {
        if (question.getType() == QuestionType.SLIDE) {
            return false; // read for as long as needed
        }
        long elapsed = Duration.between(attempt.getCurrentQuestionStartedAt(), now()).toSeconds();
        return elapsed > question.getTimeLimitSeconds() + GRACE_SECONDS;
    }

    /**
     * The order this attempt goes through the questions: the authored one, or (for a quiz with shuffling)
     * a random order seeded by the attempt id, so it stays the same across requests and reloads.
     */
    static List<Question> questionOrder(Quiz quiz, List<Question> questions, long attemptId) {
        if (!quiz.isShuffleQuestions()) {
            return questions;
        }
        // A slide explains the questions after it: they are mixed only among themselves.
        List<Question> shuffled = new ArrayList<>(questions);
        Random random = new Random(attemptId);
        int from = 0;
        for (int i = 0; i <= shuffled.size(); i++) {
            if (i == shuffled.size() || shuffled.get(i).getType() == QuestionType.SLIDE) {
                Collections.shuffle(shuffled.subList(from, i), random);
                from = i + 1;
            }
        }
        return shuffled;
    }

    private static Question firstUnanswered(List<Question> questions, Set<Long> answered) {
        return questions.stream().filter(q -> !answered.contains(q.getId())).findFirst().orElse(null);
    }

    // ---------------------------------------------------------------- results

    @Transactional(readOnly = true)
    public QuizResultDto getResult(Long attemptId, Long studentId) {
        return review(loadOwnAttempt(attemptId, studentId));
    }

    /** The same review for the author of the quiz. */
    @Transactional(readOnly = true)
    public StudentReportDto getReport(Long attemptId, Long teacherId) {
        Attempt attempt = attemptRepository.findWithDetailsById(attemptId)
                .orElseThrow(() -> new NotFoundException("error.attempt.notFound"));
        if (!Objects.equals(attempt.getQuiz().getAuthor().getId(), teacherId)) {
            throw new AccessDeniedException("error.stats.notAuthor");
        }
        return new StudentReportDto(attempt.getStudent().getId(), attempt.getStudent().getFullName(),
                attempt.getFinishedAt(), attempt.getLeftPageCount(), review(attempt));
    }

    private QuizResultDto review(Attempt attempt) {
        Long attemptId = attempt.getId();
        if (!attempt.isCompleted()) {
            throw new NotFoundException("error.attempt.notCompleted");
        }
        Quiz quiz = attempt.getQuiz();
        Map<Long, AttemptAnswer> byQuestion = attemptAnswerRepository.findByAttemptIdWithDetails(attemptId).stream()
                .collect(Collectors.toMap(a -> a.getQuestion().getId(), Function.identity()));

        List<QuizResultDto.Item> items = new ArrayList<>();
        int number = 1;
        for (Question question : questionRepository.findWithOptionsByQuizId(quiz.getId())) {
            AttemptAnswer answer = byQuestion.get(question.getId());
            if (answer == null || question.getType() == QuestionType.SLIDE) {
                continue; // added after this attempt was made, or nothing to review
            }
            List<OptionView> correct = !question.getType().isChoice() ? List.of()
                    : question.getOptions().stream().filter(AnswerOption::isCorrect)
                    .map(AttemptService::view).toList();
            List<OptionView> selected = answer.getSelectedOptions().stream()
                    .sorted(Comparator.comparingInt(AnswerOption::getOrderIndex))
                    .map(AttemptService::view).toList();
            items.add(new QuizResultDto.Item(number++, question.getType(), question.getText(), question.getImageUrl(),
                    selected, correct, QuestionPresenter.given(question, answer.getTextAnswer()),
                    QuestionPresenter.solution(question), question.getType().isGraded(), answer.isCorrect(), question.getExplanation()));
        }
        return new QuizResultDto(attempt.getId(), quiz.getId(), quiz.getTitle(),
                quiz.getCategory() == null ? null : quiz.getCategory().getCode(),
                quiz.getCategory() == null ? null : quiz.getCategory().getName(),
                attempt.getScorePercent() == null ? 0 : attempt.getScorePercent(),
                attempt.getCorrectCount(), attempt.getIncorrectCount(), attempt.getTimeSpentSeconds(),
                attempt.isLive(), quiz.isFlashcards(), items);
    }

    @Transactional(readOnly = true)
    public MyAttemptsDto myAttempts(Long studentId, String query, StatsPeriod period) {
        LocalDateTime now = now();
        List<Attempt> all = attemptRepository.findCompletedByStudent(studentId, StatsPeriod.ALL.from(now), "%");
        String pattern = "%" + (query == null ? "" : query.trim().toLowerCase(Locale.ROOT)) + "%";
        List<Attempt> filtered = attemptRepository.findCompletedByStudent(studentId, period.from(now), pattern);

        int avg = (int) Math.round(all.stream().mapToInt(this::score).average().orElse(0));
        int best = all.stream().mapToInt(this::score).max().orElse(0);
        List<AttemptRowDto> rows = filtered.stream().map(a -> new AttemptRowDto(a.getId(), a.getQuiz().getTitle(),
                a.getQuiz().getCategory() == null ? null : a.getQuiz().getCategory().getCode(),
                a.getQuiz().getCategory() == null ? null : a.getQuiz().getCategory().getName(),
                a.getFinishedAt(), score(a), a.getTimeSpentSeconds(), a.isLive())).toList();
        return new MyAttemptsDto(all.size(), avg, best, rows);
    }

    private int score(Attempt a) {
        return a.getScorePercent() == null ? 0 : a.getScorePercent();
    }

    private static OptionView view(AnswerOption option) {
        return new OptionView(option.getId(), option.getLetter(), option.getText());
    }

    private Attempt loadOwnAttempt(Long attemptId, Long studentId) {
        Attempt attempt = attemptRepository.findWithDetailsById(attemptId)
                .orElseThrow(() -> new NotFoundException("error.attempt.notFound"));
        if (!Objects.equals(attempt.getStudent().getId(), studentId)) {
            throw new AccessDeniedException("error.attempt.notYours");
        }
        return attempt;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
