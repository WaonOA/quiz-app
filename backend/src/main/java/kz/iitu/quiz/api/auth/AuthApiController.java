package kz.iitu.quiz.api.auth;

import kz.iitu.quiz.security.PasswordResetService;
import kz.iitu.quiz.service.LiveSessionService;
import jakarta.validation.Valid;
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
    private final RefreshTokenService refreshTokenService;
    private final AuthTokens authTokens;
    private final LiveSessionService liveSessionService;
    private final PasswordResetService passwordResetService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return authTokens.issue(userService.register(request, request.getLanguage()), null);
    }

    /** A temporary student account for one Live game; only given out for the PIN of a running game. */
    @PostMapping("/guest")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse guest(@Valid @RequestBody GuestRequest request) {
        Long sessionId = liveSessionService.findActiveSessionIdByPin(request.pin());
        liveSessionService.requireFreeNickname(sessionId, request.nickname());
        return authTokens.issue(userService.registerGuest(request.nickname(), request.avatar(), request.language()), null);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authTokens.issue(userService.authenticate(request.email(), request.password(), request.language()), null);
    }

    /** Always 204, whether or not the email belongs to an account. */
    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.request(request.email());
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.reset(request.token(), request.newPassword());
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(request.refreshToken());
        return authTokens.issue(userService.getUser(rotation.userId()), rotation.newRawToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        refreshTokenService.revoke(request.refreshToken());
    }
}
