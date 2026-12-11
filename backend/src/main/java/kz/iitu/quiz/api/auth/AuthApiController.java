package kz.iitu.quiz.api.auth;

import jakarta.validation.Valid;
import kz.iitu.quiz.api.me.MeResponse;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.security.JwtService;
import kz.iitu.quiz.security.RefreshTokenService;
import kz.iitu.quiz.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthApiController {

    private final UserService userService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return tokens(userService.register(request, request.getLanguage()), null);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return tokens(userService.authenticate(request.email(), request.password(), request.language()), null);
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(request.refreshToken());
        return tokens(userService.getUser(rotation.userId()), rotation.newRawToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        refreshTokenService.revoke(request.refreshToken());
    }

    private AuthResponse tokens(AppUserDetails user, String refreshToken) {
        String refresh = refreshToken != null ? refreshToken : refreshTokenService.issue(user.getId());
        return new AuthResponse(jwtService.issueAccessToken(user), refresh, jwtService.accessTtlSeconds(),
                MeResponse.from(user));
    }
}
