package kz.iitu.quiz.dto.classroom;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClassroomRequest(
        @NotBlank(message = "{validation.className.required}")
        @Size(max = 100, message = "{validation.className.tooLong}")
        String name) {
}
