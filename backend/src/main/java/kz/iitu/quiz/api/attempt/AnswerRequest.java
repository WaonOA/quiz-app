package kz.iitu.quiz.api.attempt;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Choice types send {@code optionIds}; typed, ordered and matched answers send {@code texts}.
 * Both empty or null = no answer (the timer ran out).
 */
public record AnswerRequest(@NotNull Long attemptId, @NotNull Long questionId, List<Long> optionIds, List<String> texts) {
}
