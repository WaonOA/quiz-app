package kz.iitu.quiz.service;

import kz.iitu.quiz.dto.ReviewDto;
import kz.iitu.quiz.entity.AnswerOption;
import kz.iitu.quiz.entity.Question;
import kz.iitu.quiz.entity.ReviewItem;
import kz.iitu.quiz.entity.User;
import kz.iitu.quiz.exception.ConflictException;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.repository.AttemptAnswerRepository;
import kz.iitu.quiz.repository.QuestionRepository;
import kz.iitu.quiz.repository.ReviewItemRepository;
import kz.iitu.quiz.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Spaced repetition of mistakes. The list is brought up to date from the finished attempts whenever the student
 * opens it, so regular quizzes and Live games need to know nothing about it.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ReviewService {

    private final ReviewItemRepository reviewItemRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final QuestionRepository questionRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public ReviewDto next(Long studentId) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<ReviewItem> items = upToDate(studentId, now);
        List<ReviewItem> active = items.stream().filter(i -> !i.isLearned()).toList();
        List<ReviewItem> due = active.stream().filter(i -> i.isDue(now)).toList();
        LocalDateTime nextDue = due.isEmpty()
                ? active.stream().map(ReviewItem::getDueAt).min(Comparator.naturalOrder()).orElse(null) : null;
        return new ReviewDto(due.size(), active.size(), items.size() - active.size(), nextDue,
                due.isEmpty() ? null : show(due.get(0)));
    }

    public ReviewDto.Result answer(Long studentId, Long questionId, Collection<Long> optionIds, List<String> texts) {
        LocalDateTime now = LocalDateTime.now(clock);
        // A question that is not due is refused: sending an answer twice must not skip an interval.
        ReviewItem item = upToDate(studentId, now).stream()
                .filter(i -> i.getQuestion().getId().equals(questionId) && i.isDue(now))
                .findFirst().orElseThrow(() -> new ConflictException("error.review.notDue"));
        Question question = item.getQuestion();
        boolean correct = AnswerChecker.evaluate(question, optionIds, texts).correct();
        item.answered(correct, now);
        return new ReviewDto.Result(correct,
                question.getType().isChoice() ? question.getOptions().stream().filter(AnswerOption::isCorrect)
                        .map(AnswerOption::getId).toList() : List.of(),
                QuestionPresenter.solution(question), question.getExplanation(),
                item.isLearned(), item.isLearned() ? null : item.getDueAt());
    }

    /** Adds new mistakes and restarts the questions that were answered wrong again in a quiz. */
    private List<ReviewItem> upToDate(Long studentId, LocalDateTime now) {
        User student = userRepository.findLockedById(studentId)
                .orElseThrow(() -> new NotFoundException("error.404.text"));
        List<ReviewItem> items = new ArrayList<>(reviewItemRepository.findByStudent(studentId));
        Map<Long, ReviewItem> byQuestion = items.stream()
                .collect(Collectors.toMap(i -> i.getQuestion().getId(), Function.identity()));
        for (Object[] row : attemptAnswerRepository.lastMistakes(studentId)) {
            ReviewItem item = byQuestion.get((Long) row[0]);
            if (item == null) {
                items.add(reviewItemRepository.save(
                        new ReviewItem(student, questionRepository.getReferenceById((Long) row[0]), now)));
            } else if (((LocalDateTime) row[1]).isAfter(item.getUpdatedAt())) {
                item.restart(now);
            }
        }
        items.sort(Comparator.comparing(ReviewItem::getDueAt).thenComparing(ReviewItem::getId));
        return items;
    }

    private static ReviewDto.ReviewQuestion show(ReviewItem item) {
        Question q = item.getQuestion();
        QuestionPresenter.Shown shown = QuestionPresenter.show(q, true, item.getId() * 31 + item.getRepetitions());
        return new ReviewDto.ReviewQuestion(q.getId(), q.getQuiz().getTitle(), q.getType(), q.getText(),
                q.getImageUrl(), shown.options(), shown.matches());
    }
}
