package kz.iitu.quiz.dto.live;

/** /topic/live/{id}/progress (host only) — "answered X / N". */
public record ProgressMessage(Long questionId, long answered, long total) {
}
