package kz.iitu.quiz.api.auth;

import jakarta.validation.constraints.NotBlank;

/** {@code language} is the client's current interface language, saved if the user has none yet. */
public record LoginRequest(@NotBlank(message = "{validation.email.required}") String email,
                           @NotBlank(message = "{validation.password.required}") String password,
                           String language) {
}
