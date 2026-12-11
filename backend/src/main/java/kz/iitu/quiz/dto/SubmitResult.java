package kz.iitu.quiz.dto;

public record SubmitResult(Long attemptId, Long quizId, boolean finished) {
}
