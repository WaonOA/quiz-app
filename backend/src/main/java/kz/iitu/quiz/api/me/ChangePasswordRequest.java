package kz.iitu.quiz.api.me;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The current password (to prove it is the owner) and the new one, with the registration rules. */
public record ChangePasswordRequest(
        @NotBlank(message = "{validation.currentPassword.required}")
        String currentPassword,
        @NotBlank(message = "{validation.password.required}")
        @Size(min = 8, max = 100, message = "{validation.password.size}")
        String newPassword) {
}
