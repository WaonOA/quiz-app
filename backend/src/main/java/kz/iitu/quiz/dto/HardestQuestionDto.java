package kz.iitu.quiz.dto;

import kz.iitu.quiz.entity.QuestionType;

public record HardestQuestionDto(Long questionId, String text, QuestionType type, long answers, int correctPercent) {
}
