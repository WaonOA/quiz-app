package kz.iitu.quiz.dto;

/** {@code leftPageCount}: how often the student left the page during the best attempt. */
public record LeaderboardRowDto(int place, Long studentId, String studentName, int bestScore, long timeSpentSeconds,
                                int leftPageCount) {

    public String timeSpentLabel() {
        return Durations.clock(timeSpentSeconds);
    }
}
