package kz.iitu.quiz.api.auth;

import kz.iitu.quiz.api.me.MeResponse;

/** {@code expiresIn}: lifetime of the access token in seconds. */
public record AuthResponse(String accessToken, String refreshToken, long expiresIn, MeResponse user) {
}
