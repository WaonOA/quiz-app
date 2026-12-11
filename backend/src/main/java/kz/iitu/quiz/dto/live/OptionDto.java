package kz.iitu.quiz.dto.live;

/** Answer option as sent during a question — deliberately has no "correct" flag. */
public record OptionDto(Long id, String letter, String text) {
}
