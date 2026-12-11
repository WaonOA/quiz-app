package kz.iitu.quiz.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kz.iitu.quiz.entity.Role;
import lombok.Data;

@Data
public class RegisterForm {

    @NotBlank(message = "{validation.fullName.required}")
    @Size(max = 120, message = "{validation.fullName.tooLong}")
    private String fullName;

    @NotBlank(message = "{validation.email.required}")
    @Email(message = "{validation.email.invalid}")
    @Size(max = 160, message = "{validation.email.tooLong}")
    private String email;

    @NotBlank(message = "{validation.password.required}")
    @Size(min = 8, max = 100, message = "{validation.password.size}")
    private String password;

    @NotNull(message = "{validation.role.required}")
    private Role role = Role.STUDENT;
}
