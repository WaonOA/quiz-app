package kz.iitu.quiz.dto;

public record LeaderboardRowDto(int place, Long studentId, String studentName, int bestScore, long timeSpentSeconds) {

    public String timeSpentLabel() {
        return Durations.clock(timeSpentSeconds);
    }
}
