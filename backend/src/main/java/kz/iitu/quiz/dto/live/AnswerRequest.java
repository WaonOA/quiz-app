package kz.iitu.quiz.dto.live;

import java.util.List;

/** Payload of /app/live/{id}/answer. */
public record AnswerRequest(Long questionId, List<Long> optionIds, List<String> texts) {
}
