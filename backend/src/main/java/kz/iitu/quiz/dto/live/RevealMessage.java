package kz.iitu.quiz.dto.live;

import java.util.List;

/** /topic/live/{id}/reveal — sent only after the question is closed. */
public record RevealMessage(Long questionId,
                            int index,
                            int total,
                            boolean last,
                            List<Long> correctOptionIds,
                            List<String> correctTexts,
                            List<String> openAnswers,
                            long correctCount,
                            List<OptionCount> distribution,
                            long answered,
                            List<LeaderboardEntry> leaderboard) {
}
