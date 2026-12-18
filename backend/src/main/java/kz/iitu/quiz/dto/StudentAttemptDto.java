package kz.iitu.quiz.dto;

import java.time.LocalDateTime;

/** One attempt in the teacher's list; {@code completed} is false for running and abandoned attempts. */
public record StudentAttemptDto(Long attemptId, Long studentId, String studentName, LocalDateTime startedAt,
                                boolean completed, int scorePercent, int correctCount, int incorrectCount,
                                long timeSpentSeconds, boolean live, int leftPageCount) {
}
