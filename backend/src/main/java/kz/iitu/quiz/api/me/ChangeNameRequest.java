package kz.iitu.quiz.api.me;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The new full name; surrounding spaces are dropped. */
public record ChangeNameRequest(
        @NotBlank(message = "{validation.fullName.required}")
        @Size(max = 120, message = "{validation.fullName.tooLong}")
        String fullName) {
}
