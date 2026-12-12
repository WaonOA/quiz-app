package kz.iitu.quiz.api.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Joining a running Live game without registration. */
public record GuestRequest(String pin,
                           @NotBlank(message = "{validation.nickname.required}")
                           @Size(max = 30, message = "{validation.nickname.tooLong}") String nickname,
                           String avatar,
                           String language) {
}
