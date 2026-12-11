package kz.iitu.quiz.i18n;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.service.UserService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.web.servlet.LocaleResolver;

import java.io.IOException;
import java.util.Optional;

/**
 * After login: switch to the user's saved language; if they have none yet, save the language they logged in
 * with. Then go to the Dashboard.
 */
public class LanguageAwareLoginSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final LocaleResolver localeResolver;
    private final ObjectProvider<UserService> userService;

    public LanguageAwareLoginSuccessHandler(LocaleResolver localeResolver, ObjectProvider<UserService> userService) {
        super("/dashboard");
        setAlwaysUseDefaultTargetUrl(true);
        this.localeResolver = localeResolver;
        this.userService = userService;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        if (authentication.getPrincipal() instanceof AppUserDetails user) {
            Optional<SupportedLanguage> saved = SupportedLanguage.fromCode(user.getPreferredLanguage());
            if (saved.isPresent()) {
                localeResolver.setLocale(request, response, saved.get().getLocale());
            } else {
                SupportedLanguage current = SupportedLanguage.of(localeResolver.resolveLocale(request));
                UserService users = userService.getIfAvailable();
                if (users != null) {
                    users.updatePreferredLanguage(user.getId(), current.getCode());
                    user.setPreferredLanguage(current.getCode());
                }
            }
        }
        super.onAuthenticationSuccess(request, response, authentication);
    }
}
