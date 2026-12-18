package kz.iitu.quiz.dto.live;

import java.util.List;

/** /topic/live/{id}/away (host only) — players who left the game page, most often first. */
public record AwayMessage(List<Entry> entries) {

    public record Entry(Long participantId, String nickname, int count) {
    }
}
