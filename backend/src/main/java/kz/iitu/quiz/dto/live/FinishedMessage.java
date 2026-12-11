package kz.iitu.quiz.dto.live;

import java.util.List;

/** /topic/live/{id}/finished — full final ranking (the first three form the podium). */
public record FinishedMessage(List<LeaderboardEntry> leaderboard) {
}
