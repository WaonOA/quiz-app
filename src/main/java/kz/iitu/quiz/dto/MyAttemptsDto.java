package kz.iitu.quiz.dto;

import java.util.List;

public record MyAttemptsDto(long totalAttempts, int averageScore, int bestScore, List<AttemptRowDto> rows) {
}
