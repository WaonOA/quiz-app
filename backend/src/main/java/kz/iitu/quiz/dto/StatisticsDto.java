package kz.iitu.quiz.dto;

import java.util.List;

public record StatisticsDto(List<QuizOptionDto> quizzes,
                            Long selectedQuizId,
                            StatsPeriod period,
                            int averageScore,
                            long attempts,
                            long completedAttempts,
                            int completionRate,
                            List<Long> distribution,
                            List<HardestQuestionDto> hardestQuestions,
                            List<LeaderboardRowDto> leaderboard) {

    public static final List<String> BUCKET_LABELS = List.of("0–20", "21–40", "41–60", "61–80", "81–100");

    public boolean hasQuiz() {
        return selectedQuizId != null;
    }

    public List<String> bucketLabels() {
        return BUCKET_LABELS;
    }
}
