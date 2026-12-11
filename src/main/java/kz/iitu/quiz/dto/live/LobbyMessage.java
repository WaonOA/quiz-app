package kz.iitu.quiz.dto.live;

import java.util.List;

/** /topic/live/{id}/lobby — everyone who joined so far. */
public record LobbyMessage(int count, List<ParticipantDto> participants) {
}
