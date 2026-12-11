package kz.iitu.quiz.api.quiz;

import kz.iitu.quiz.dto.QuizCardDto;
import kz.iitu.quiz.dto.QuizForm;

/** Builder data for the author: the quiz summary (status, join code) and the editable form. */
public record QuizEditResponse(QuizCardDto quiz, QuizForm form) {
}
