package kz.iitu.quiz.api.me;

import jakarta.validation.Valid;
import kz.iitu.quiz.api.auth.AuthResponse;
import kz.iitu.quiz.api.auth.AuthTokens;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.security.RefreshTokenService;
import kz.iitu.quiz.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class MeApiController {

    private final UserService userService;
    private final RefreshTokenService refreshTokenService;
    private final AuthTokens authTokens;

    @GetMapping
    public MeResponse me(@AuthenticationPrincipal AppUserDetails me) {
        return MeResponse.from(userService.getUser(me.getId()));
    }

    @PatchMapping
    public MeResponse update(@AuthenticationPrincipal AppUserDetails me, @RequestBody UpdateMeRequest request) {
        userService.updatePreferredLanguage(me.getId(), request.language());
        return MeResponse.from(userService.getUser(me.getId()));
    }

    @PutMapping("/name")
    public MeResponse changeName(@AuthenticationPrincipal AppUserDetails me,
                                 @Valid @RequestBody ChangeNameRequest request) {
        userService.changeName(me.getId(), request.fullName());
        return MeResponse.from(userService.getUser(me.getId()));
    }

    @PutMapping("/avatar")
    public MeResponse changeAvatar(@AuthenticationPrincipal AppUserDetails me,
                                   @RequestBody ChangeAvatarRequest request) {
        userService.changeAvatar(me.getId(), request.avatar());
        return MeResponse.from(userService.getUser(me.getId()));
    }

    /**
     * Checks the current password, saves the new one and signs out every other device (all refresh tokens
     * are revoked). Returns a fresh token pair so this tab stays signed in.
     */
    @PostMapping("/password")
    public AuthResponse changePassword(@AuthenticationPrincipal AppUserDetails me,
                                       @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(me.getId(), request.currentPassword(), request.newPassword());
        refreshTokenService.revokeAll(me.getId());
        return authTokens.issue(userService.getUser(me.getId()), null);
    }
}
