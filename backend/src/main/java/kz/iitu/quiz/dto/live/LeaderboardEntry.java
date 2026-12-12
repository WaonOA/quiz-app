package kz.iitu.quiz.dto.live;

/** {@code change} > 0 means the participant moved up that many places since the previous reveal. */
public record LeaderboardEntry(Long participantId, int place, String nickname, String avatar, int score,
                               int change) {
}
