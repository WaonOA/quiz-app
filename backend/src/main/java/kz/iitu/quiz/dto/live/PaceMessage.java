package kz.iitu.quiz.dto.live;

import java.util.List;

/** /topic/live/{id}/pace — self-paced game: how far every participant is. Only for teachers. */
public record PaceMessage(int total, int finished, List<Entry> entries) {

    /** {@code passed}: questions answered or timed out. */
    public record Entry(Long participantId, int place, String nickname, String avatar, int score, int passed) {
    }
}
