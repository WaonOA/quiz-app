package kz.iitu.quiz.dto.live;

import java.util.List;

/**
 * /topic/live/{id}/question. Clients compute the countdown as
 * {@code serverStartTime + timeLimitSeconds*1000 - serverNow}, so their own clock offset doesn't matter.
 */
public record QuestionMessage(Long questionId,
                              int index,
                              int total,
                              String text,
                              String body,
                              String type,
                              String imageUrl,
                              List<OptionDto> options,
                              List<String> matches,
                              int timeLimitSeconds,
                              long serverStartTime,
                              long serverNow) {
}
