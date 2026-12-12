package kz.iitu.quiz.api.me;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.entity.Role;

/** The signed-in user. {@code language} is "ru" / "kk" / "en" or null if never chosen. */
public record MeResponse(Long id, String fullName, String email, Role role, String language, boolean guest,
                         String avatar) {

    public static MeResponse from(AppUserDetails user) {
        return new MeResponse(user.getId(), user.getFullName(), user.getUsername(), user.getRole(),
                user.getPreferredLanguage(), user.isGuest(), user.getAvatar());
    }
}
