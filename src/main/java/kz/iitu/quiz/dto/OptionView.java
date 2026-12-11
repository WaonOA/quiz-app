package kz.iitu.quiz.dto;

/** Answer option as shown to a student while taking a quiz — deliberately has no "correct" flag. */
public record OptionView(Long id, String letter, String text) {
}
