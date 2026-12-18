package kz.iitu.quiz.dto;

/** A public quiz with the number of times it was finished. */
public record PopularQuizDto(QuizCardDto quiz, long plays) {
}
