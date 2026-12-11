package kz.iitu.quiz.dto.live;

/** /user/queue/live/answer-ack; {@code status} is a code ("RECEIVED") the client translates. */
public record AnswerAck(Long questionId, String status) {
}
