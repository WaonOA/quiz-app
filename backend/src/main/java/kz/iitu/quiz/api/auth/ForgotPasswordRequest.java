package kz.iitu.quiz.api.auth;

import jakarta.validation.constraints.NotBlank;

public record ForgotPasswordRequest(@NotBlank(message = "{validation.email.required}") String email) {
}
