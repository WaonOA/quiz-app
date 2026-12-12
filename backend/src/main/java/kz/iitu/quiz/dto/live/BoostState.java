package kz.iitu.quiz.dto.live;

import java.util.List;

/**
 * /user/queue/live/boosts — which boosters the player has used; {@code activeDouble} and {@code hiddenOptionIds}
 * belong to the question {@code questionId}.
 */
public record BoostState(boolean doubleUsed, boolean fiftyUsed, Long questionId, boolean activeDouble,
                         List<Long> hiddenOptionIds) {
}
