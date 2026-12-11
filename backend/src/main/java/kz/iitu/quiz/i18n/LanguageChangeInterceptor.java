package kz.iitu.quiz.i18n;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.service.UserService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.i18n.LocaleChangeInterceptor;

import java.util.Objects;
import java.util.Optional;

/**
 * {@code ?lang=ru|kk|en} switches the interface language (stored in the {@code lang} cookie by the locale resolver).
 * Unsupported values such as {@code ?lang=kz} or {@code ?lang=de} are ignored. For a signed-in user the choice is
 * also saved as {@code User.preferredLanguage}, so it follows them to other browsers.
 */
public class LanguageChangeInterceptor extends LocaleChangeInterceptor {

    private final ObjectProvider<UserService> userService;

    public LanguageChangeInterceptor(ObjectProvider<UserService> userService) {
        this.userService = userService;
        setParamName(AppLocaleResolver.COOKIE_NAME);
        setHttpMethods("GET");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws ServletException {
        if (!"GET".equalsIgnoreCase(request.getMethod())) {
            return true; // never parse a (multipart) POST body just to look for ?lang
        }
        Optional<SupportedLanguage> language = SupportedLanguage.fromCode(request.getParameter(getParamName()));
        if (language.isEmpty()) {
            return true;
        }
        super.preHandle(request, response, handler);
        rememberForUser(language.get());
        return true;
    }

    private void rememberForUser(SupportedLanguage language) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppUserDetails user
                && !Objects.equals(user.getPreferredLanguage(), language.getCode())) {
            UserService users = userService.getIfAvailable();
            if (users != null) {
                users.updatePreferredLanguage(user.getId(), language.getCode());
                user.setPreferredLanguage(language.getCode());
            }
        }
    }
}
