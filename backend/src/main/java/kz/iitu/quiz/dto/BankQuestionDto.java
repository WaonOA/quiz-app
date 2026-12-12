package kz.iitu.quiz.dto;

/** A question of the bank, ready to be added to a quiz: {@code question} has no ids, only {@code sourceId}. */
public record BankQuestionDto(Long id, String quizTitle, String authorName, boolean own, QuestionForm question) {
}
