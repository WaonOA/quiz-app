package kz.iitu.quiz.dto.live;

/** Data rendered into the host / player pages; everything else arrives over WebSocket. */
public record LiveSessionInfo(Long sessionId, String pin, Long quizId, String quizTitle, int totalQuestions,
                              String status) {
}
