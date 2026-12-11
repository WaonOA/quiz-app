package kz.iitu.quiz.api.attempt;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/** {@code optionIds} empty or null = no answer (the timer ran out). */
public record AnswerRequest(@NotNull Long attemptId, @NotNull Long questionId, List<Long> optionIds) {
}
