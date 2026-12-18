package kz.iitu.quiz.api.me;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.UserProfileDto;
import kz.iitu.quiz.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Someone's public profile. */
@RestController
@RequiredArgsConstructor
public class UserProfileApiController {

    private final ProfileService profileService;

    @GetMapping("/api/v1/users/{id}")
    public UserProfileDto profile(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me) {
        return profileService.publicProfile(id, me.getId());
    }
}
