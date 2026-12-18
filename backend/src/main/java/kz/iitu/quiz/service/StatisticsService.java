package kz.iitu.quiz.service;

import kz.iitu.quiz.repository.QuestionRepository;
import kz.iitu.quiz.entity.Question;
import kz.iitu.quiz.entity.Quiz;
import kz.iitu.quiz.dto.*;
import kz.iitu.quiz.entity.Attempt;
import kz.iitu.quiz.entity.QuestionType;
import kz.iitu.quiz.exception.AccessDeniedException;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.repository.AttemptAnswerRepository;
import kz.iitu.quiz.repository.AttemptRepository;
import kz.iitu.quiz.repository.QuizRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StatisticsService {

    static final int HARDEST_LIMIT = 5;

    /** With fewer answers a question is not called easy or hard. */
    static final int MIN_ANSWERS = 5;
    static final int EASY_FROM = 90;
    static final int HARD_TO = 40;

    /** Best score first; on equal score the faster attempt wins; then the earlier one. */
    static final Comparator<Attempt> BEST_FIRST = Comparator
            .comparing((Attempt a) -> a.getScorePercent() == null ? 0 : a.getScorePercent(), Comparator.reverseOrder())
            .thenComparingLong(Attempt::getTimeSpentSeconds)
            .thenComparing(Attempt::getFinishedAt, Comparator.nullsLast(Comparator.naturalOrder()));

    private final QuizRepository quizRepository;
    private final AttemptRepository attemptRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final QuestionRepository questionRepository;
    private final Clock clock;

    public StatisticsDto getStatistics(Long teacherId, Long quizId, StatsPeriod period) {
        List<QuizOptionDto> quizzes = quizRepository.findByAuthorIdOrderByUpdatedAtDesc(teacherId).stream()
                .map(q -> new QuizOptionDto(q.getId(), q.getTitle()))
                .toList();

        if (quizId != null && quizzes.stream().noneMatch(q -> q.id().equals(quizId))) {
            if (quizRepository.existsById(quizId)) {
                throw new AccessDeniedException("error.stats.notAuthor");
            }
            throw new NotFoundException("error.quiz.notFound");
        }
        if (quizzes.isEmpty()) {
            return new StatisticsDto(quizzes, null, period, 0, 0, 0, 0,
                    List.of(0L, 0L, 0L, 0L, 0L), List.of(), List.of());
        }
        Long selected = quizId != null ? quizId : quizzes.get(0).id();
        LocalDateTime from = period.from(LocalDateTime.now(clock));

        Double avg = attemptRepository.averageScore(selected, from);
        long started = attemptRepository.countStarted(selected, from);
        long completed = attemptRepository.countCompleted(selected, from);
        int completionRate = started == 0 ? 0 : (int) Math.round(completed * 100.0 / started);

        return new StatisticsDto(quizzes, selected, period,
                avg == null ? 0 : (int) Math.round(avg), started, completed, completionRate,
                distribution(selected, from), hardestQuestions(selected, from),
                buildLeaderboard(attemptRepository.findCompletedForQuiz(selected, from)));
    }

    /** Every attempt at the teacher's quiz, newest first. */
    public List<StudentAttemptDto> attempts(Long teacherId, Long quizId, StatsPeriod period) {
        requireAuthor(teacherId, quizId);
        return attemptRepository.findForQuiz(quizId, period.from(LocalDateTime.now(clock))).stream()
                .map(a -> new StudentAttemptDto(a.getId(), a.getStudent().getId(), a.getStudent().getFullName(),
                        a.getStartedAt(), a.isCompleted(), a.getScorePercent() == null ? 0 : a.getScorePercent(),
                        a.getCorrectCount(), a.getIncorrectCount(), a.getTimeSpentSeconds(), a.isLive(),
                        a.getLeftPageCount()))
                .toList();
    }

    private void requireAuthor(Long teacherId, Long quizId) {
        Quiz quiz = quizRepository.findById(quizId).orElseThrow(() -> new NotFoundException("error.quiz.notFound"));
        if (!quiz.getAuthor().getId().equals(teacherId)) {
            throw new AccessDeniedException("error.stats.notAuthor");
        }
    }

    /** Every graded question that was answered, hardest first. */
    public List<QuestionAnalysisDto> questions(Long teacherId, Long quizId, StatsPeriod period) {
        requireAuthor(teacherId, quizId);
        LocalDateTime from = period.from(LocalDateTime.now(clock));
        Map<Long, Question> questions = questionRepository.findWithOptionsByQuizId(quizId).stream()
                .collect(Collectors.toMap(Question::getId, q -> q));
        Map<Long, Long> picked = counts(attemptAnswerRepository.optionCounts(quizId, from));
        Map<Long, Long> skipped = counts(attemptAnswerRepository.skippedCounts(quizId, from));
        Map<Long, List<Object[]>> wrongTexts = attemptAnswerRepository.wrongTexts(quizId, from).stream()
                .collect(Collectors.groupingBy(r -> (Long) r[0]));

        return attemptAnswerRepository.questionCorrectness(quizId, from).stream().map(r -> {
            Question q = questions.get((Long) r[0]);
            long total = ((Number) r[4]).longValue();
            int percent = (int) Math.round(((Number) r[3]).longValue() * 100.0 / total);
            List<QuestionAnalysisDto.Option> options = !q.getType().isChoice() ? List.of()
                    : q.getOptions().stream().map(o -> new QuestionAnalysisDto.Option(o.getId(), o.getLetter(),
                    o.getText(), o.isCorrect(), picked.getOrDefault(o.getId(), 0L))).toList();
            return new QuestionAnalysisDto(q.getId(), q.getType(), q.getText(), total, percent,
                    skipped.getOrDefault(q.getId(), 0L), difficulty(total, percent), options,
                    q.getType().isChoice() ? topWrongOption(options)
                            : topWrongText(q, wrongTexts.getOrDefault(q.getId(), List.of())));
        }).toList();
    }

    static QuestionAnalysisDto.Difficulty difficulty(long answers, int correctPercent) {
        if (answers < MIN_ANSWERS) {
            return QuestionAnalysisDto.Difficulty.UNKNOWN;
        }
        return correctPercent >= EASY_FROM ? QuestionAnalysisDto.Difficulty.EASY
                : correctPercent <= HARD_TO ? QuestionAnalysisDto.Difficulty.HARD
                : QuestionAnalysisDto.Difficulty.NORMAL;
    }

    /** On equal counts the first option wins. */
    private static QuestionAnalysisDto.WrongAnswer topWrongOption(List<QuestionAnalysisDto.Option> options) {
        QuestionAnalysisDto.Option top = null;
        for (QuestionAnalysisDto.Option o : options) {
            if (!o.correct() && o.count() > 0 && (top == null || o.count() > top.count())) {
                top = o;
            }
        }
        return top == null ? null : new QuestionAnalysisDto.WrongAnswer(
                new OptionView(top.id(), top.letter(), top.text()), List.of(), top.count());
    }

    /** "Rome" and "rome" are one answer, shown the way it was typed first in the alphabet. */
    private static QuestionAnalysisDto.WrongAnswer topWrongText(Question question, List<Object[]> rows) {
        Map<String, Long> counts = new TreeMap<>();
        Map<String, String> shown = new HashMap<>();
        rows.stream().sorted(Comparator.comparing(r -> (String) r[1])).forEach(r -> {
            String key = AnswerChecker.normalize((String) r[1]);
            counts.merge(key, ((Number) r[2]).longValue(), Long::sum);
            shown.putIfAbsent(key, (String) r[1]);
        });
        String top = null;
        for (Map.Entry<String, Long> e : counts.entrySet()) {
            if (top == null || e.getValue() > counts.get(top)) {
                top = e.getKey();
            }
        }
        return top == null ? null : new QuestionAnalysisDto.WrongAnswer(null,
                QuestionPresenter.given(question, shown.get(top)), counts.get(top));
    }

    private static Map<Long, Long> counts(List<Object[]> rows) {
        return rows.stream().collect(Collectors.toMap(r -> (Long) r[0], r -> ((Number) r[1]).longValue()));
    }

    private List<Long> distribution(Long quizId, LocalDateTime from) {
        List<Object[]> rows = attemptRepository.scoreDistribution(quizId, from);
        if (rows.isEmpty() || rows.get(0) == null) {
            return List.of(0L, 0L, 0L, 0L, 0L);
        }
        return Arrays.stream(rows.get(0)).map(v -> v == null ? 0L : ((Number) v).longValue()).toList();
    }

    private List<HardestQuestionDto> hardestQuestions(Long quizId, LocalDateTime from) {
        return attemptAnswerRepository.questionCorrectness(quizId, from).stream()
                .limit(HARDEST_LIMIT)
                .map(r -> {
                    long correct = ((Number) r[3]).longValue();
                    long total = ((Number) r[4]).longValue();
                    int percent = total == 0 ? 0 : (int) Math.round(correct * 100.0 / total);
                    return new HardestQuestionDto((Long) r[0], (String) r[1], (QuestionType) r[2], total, percent);
                })
                .toList();
    }

    /** Best completed attempt of each student, ranked by score (desc), then time spent (asc). */
    public List<LeaderboardRowDto> buildLeaderboard(List<Attempt> completedAttempts) {
        Map<Long, Attempt> bestByStudent = completedAttempts.stream()
                .collect(Collectors.toMap(a -> a.getStudent().getId(), a -> a,
                        (a, b) -> BEST_FIRST.compare(a, b) <= 0 ? a : b));
        List<Attempt> ranked = bestByStudent.values().stream().sorted(BEST_FIRST).toList();

        List<LeaderboardRowDto> rows = new ArrayList<>();
        for (int i = 0; i < ranked.size(); i++) {
            Attempt a = ranked.get(i);
            rows.add(new LeaderboardRowDto(i + 1, a.getStudent().getId(), a.getStudent().getFullName(),
                    a.getScorePercent() == null ? 0 : a.getScorePercent(), a.getTimeSpentSeconds(),
                    a.getLeftPageCount()));
        }
        return rows;
    }
}
