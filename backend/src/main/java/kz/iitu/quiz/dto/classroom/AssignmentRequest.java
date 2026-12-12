package kz.iitu.quiz.dto.classroom;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/** {@code opensAt} null = open right away. */
public record AssignmentRequest(
        @NotNull(message = "{validation.assignment.quiz}") Long quizId,
        LocalDateTime opensAt,
        @NotNull(message = "{validation.assignment.due}") LocalDateTime dueAt) {
}
