package kz.iitu.quiz.dto;

import kz.iitu.quiz.entity.QuestionType;

import java.util.List;

/** Questions of a quiz as cards: the question on one side, the right answer on the other. */
public record FlashcardsDto(Long quizId, String quizTitle, List<Card> cards) {

    /** Choice types fill {@code answers}, the others {@code texts}. */
    public record Card(Long questionId, QuestionType type, String text, String imageUrl, List<OptionView> answers,
                       List<String> texts, String explanation) {
    }
}
