package kz.iitu.quiz.dto;

import java.time.LocalDateTime;

public record AttemptRowDto(Long attemptId,
                            String quizTitle,
                            String categoryCode,
                            String categoryName,
                            LocalDateTime finishedAt,
                            int scorePercent,
                            long timeSpentSeconds,
                            boolean live) {

    public String timeSpentLabel() {
        return Durations.clock(timeSpentSeconds);
    }
}
