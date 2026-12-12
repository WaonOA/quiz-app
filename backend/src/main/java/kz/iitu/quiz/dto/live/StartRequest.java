package kz.iitu.quiz.dto.live;

/** How the host starts the game; without a body everyone gets each question at the same time. */
public record StartRequest(Boolean selfPaced, Boolean bonuses) {
}
