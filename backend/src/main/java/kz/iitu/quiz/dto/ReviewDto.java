package kz.iitu.quiz.dto;

import kz.iitu.quiz.entity.QuestionType;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repetition of the student's mistakes.
 *
 * @param due      how many questions wait today
 * @param learning how many are not learned yet, with the due ones
 * @param nextDue  when the next question comes if nothing is due now
 * @param question the question to answer, null when nothing is due
 */
public record ReviewDto(int due, int learning, int learned, LocalDateTime nextDue, ReviewQuestion question) {

    /** As shown before the answer: without the correct one. */
    public record ReviewQuestion(Long questionId, String quizTitle, QuestionType type, String text, String imageUrl,
                                 List<OptionView> options, List<String> matches) {
    }

    /** @param nextDue when the question comes back; after a mistake it is now, for a learned one null */
    public record Result(boolean correct, List<Long> correctOptionIds, List<String> correctTexts, String explanation,
                         boolean learned, LocalDateTime nextDue) {
    }
}
