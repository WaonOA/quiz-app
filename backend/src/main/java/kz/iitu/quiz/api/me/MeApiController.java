package kz.iitu.quiz.api.me;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class MeApiController {

    private final UserService userService;

    @GetMapping
    public MeResponse me(@AuthenticationPrincipal AppUserDetails me) {
        return MeResponse.from(userService.getUser(me.getId()));
    }

    @PatchMapping
    public MeResponse update(@AuthenticationPrincipal AppUserDetails me, @RequestBody UpdateMeRequest request) {
        userService.updatePreferredLanguage(me.getId(), request.language());
        return MeResponse.from(userService.getUser(me.getId()));
    }
}
