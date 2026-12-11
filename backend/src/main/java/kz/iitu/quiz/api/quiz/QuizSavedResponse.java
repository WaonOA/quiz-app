package kz.iitu.quiz.api.quiz;

import kz.iitu.quiz.entity.QuizStatus;

public record QuizSavedResponse(Long id, String joinCode, QuizStatus status) {
}
