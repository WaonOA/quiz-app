package kz.iitu.quiz.api.auth;

import kz.iitu.quiz.api.me.MeResponse;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.security.JwtService;
import kz.iitu.quiz.security.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Builds the token pair returned after register, login, refresh and a password change. */
@Component
@RequiredArgsConstructor
public class AuthTokens {

    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    /** Uses {@code refreshToken} when given (a rotation), otherwise issues a new one. */
    public AuthResponse issue(AppUserDetails user, String refreshToken) {
        String refresh = refreshToken != null ? refreshToken : refreshTokenService.issue(user.getId());
        return new AuthResponse(jwtService.issueAccessToken(user), refresh, jwtService.accessTtlSeconds(),
                MeResponse.from(user));
    }
}
