package kz.iitu.quiz.i18n;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.servlet.LocaleResolver;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Resolves the interface language in this order:
 * <ol>
 *     <li>the {@code lang} cookie (set by the language switcher or at login from the user's saved preference);</li>
 *     <li>the {@code Accept-Language} header, if it names one of the supported languages;</li>
 *     <li>Russian.</li>
 * </ol>
 * Only {@link SupportedLanguage supported} languages are ever returned, so a tampered cookie is ignored.
 * (Same idea as Spring's {@code CookieLocaleResolver}, but restricted to the supported languages.)
 */
public class AppLocaleResolver implements LocaleResolver {

    public static final String COOKIE_NAME = "lang";
    static final Duration COOKIE_MAX_AGE = Duration.ofDays(365);
    private static final String REQUEST_ATTRIBUTE = AppLocaleResolver.class.getName() + ".LOCALE";

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        Object cached = request.getAttribute(REQUEST_ATTRIBUTE);
        if (cached instanceof Locale locale) {
            return locale;
        }
        Locale locale = fromCookie(request)
                .or(() -> fromAcceptLanguage(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE)))
                .orElse(SupportedLanguage.DEFAULT)
                .getLocale();
        request.setAttribute(REQUEST_ATTRIBUTE, locale);
        return locale;
    }

    @Override
    public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
        SupportedLanguage language = SupportedLanguage.of(locale);
        request.setAttribute(REQUEST_ATTRIBUTE, language.getLocale());
        if (response != null) {
            ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, language.getCode())
                    .path(cookiePath(request))
                    .maxAge(COOKIE_MAX_AGE)
                    .httpOnly(true)
                    .sameSite("Lax")
                    .build();
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        }
    }

    private static Optional<SupportedLanguage> fromCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                return SupportedLanguage.fromCode(cookie.getValue());
            }
        }
        return Optional.empty();
    }

    /** First supported language by preference weight; {@code "kk-KZ,ru;q=0.8"} → Kazakh. */
    static Optional<SupportedLanguage> fromAcceptLanguage(String header) {
        if (header == null || header.isBlank()) {
            return Optional.empty();
        }
        try {
            List<Locale.LanguageRange> ranges = Locale.LanguageRange.parse(header);
            return ranges.stream()
                    .sorted(Comparator.comparingDouble(Locale.LanguageRange::getWeight).reversed())
                    .filter(r -> r.getWeight() > 0)
                    .map(r -> r.getRange().split("-")[0])
                    .map(SupportedLanguage::fromCode)
                    .flatMap(Optional::stream)
                    .findFirst();
        } catch (IllegalArgumentException e) {
            return Optional.empty(); // malformed header
        }
    }

    private static String cookiePath(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        return contextPath == null || contextPath.isEmpty() ? "/" : contextPath;
    }
}
