package kz.iitu.quiz.i18n;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.http.Cookie;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class PluralAndLocaleTest {

    private final Plural plural = new Plural(messageSource());

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    // ---------------------------------------------------------------- plural rules

    @Test
    void russianHasThreeForms() {
        assertThat(Plural.form("ru", 1)).isEqualTo("one");
        assertThat(Plural.form("ru", 21)).isEqualTo("one");
        assertThat(Plural.form("ru", 101)).isEqualTo("one");
        assertThat(Plural.form("ru", 2)).isEqualTo("few");
        assertThat(Plural.form("ru", 4)).isEqualTo("few");
        assertThat(Plural.form("ru", 22)).isEqualTo("few");
        assertThat(Plural.form("ru", 0)).isEqualTo("many");
        assertThat(Plural.form("ru", 5)).isEqualTo("many");
        assertThat(Plural.form("ru", 11)).isEqualTo("many");
        assertThat(Plural.form("ru", 12)).isEqualTo("many");
        assertThat(Plural.form("ru", 14)).isEqualTo("many");
        assertThat(Plural.form("ru", 111)).isEqualTo("many");
    }

    @Test
    void englishAndKazakhHaveOneAndMany() {
        assertThat(Plural.form("en", 1)).isEqualTo("one");
        assertThat(Plural.form("en", 2)).isEqualTo("many");
        assertThat(Plural.form("en", 21)).isEqualTo("many");
        assertThat(Plural.form("kk", 1)).isEqualTo("one");
        assertThat(Plural.form("kk", 5)).isEqualTo("many");
    }

    @Test
    void formatsQuestionsInEveryLanguage() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("ru"));
        assertThat(plural.of("plural.questions", 1)).isEqualTo("1 вопрос");
        assertThat(plural.of("plural.questions", 3)).isEqualTo("3 вопроса");
        assertThat(plural.of("plural.questions", 5)).isEqualTo("5 вопросов");
        assertThat(plural.of("plural.questions", 21)).isEqualTo("21 вопрос");
        LocaleContextHolder.setLocale(Locale.forLanguageTag("kk"));
        assertThat(plural.of("plural.questions", 5)).isEqualTo("5 сұрақ");
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        assertThat(plural.of("plural.questions", 1)).isEqualTo("1 question");
        assertThat(plural.of("plural.questions", 2)).isEqualTo("2 questions");
    }

    @Test
    void durationUsesSecondsUnderAMinute() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("ru"));
        assertThat(plural.duration(45)).isEqualTo("45 секунд");
        assertThat(plural.duration(150)).isEqualTo("3 минуты");
    }

    // ---------------------------------------------------------------- locale resolution

    @Test
    void kzIsNotALanguageCode() {
        assertThat(SupportedLanguage.fromCode("kk")).contains(SupportedLanguage.KK);
        assertThat(SupportedLanguage.fromCode(" KK ")).contains(SupportedLanguage.KK);
        assertThat(SupportedLanguage.fromCode("kz")).isEmpty();
        assertThat(SupportedLanguage.fromCode("de")).isEmpty();
        assertThat(SupportedLanguage.KK.getShortLabel()).isEqualTo("KZ");
    }

    @Test
    void acceptLanguagePicksTheFirstSupportedLanguage() {
        assertThat(AppLocaleResolver.fromAcceptLanguage("kk-KZ,ru;q=0.8")).contains(SupportedLanguage.KK);
        assertThat(AppLocaleResolver.fromAcceptLanguage("de-DE,de;q=0.9,en;q=0.5")).contains(SupportedLanguage.EN);
        assertThat(AppLocaleResolver.fromAcceptLanguage("en;q=0.3,ru;q=0.9")).contains(SupportedLanguage.RU);
        assertThat(AppLocaleResolver.fromAcceptLanguage("fr,de")).isEmpty();
        assertThat(AppLocaleResolver.fromAcceptLanguage("not a header;;;")).isEmpty();
        assertThat(AppLocaleResolver.fromAcceptLanguage(null)).isEmpty();
    }

    @Test
    void cookieWinsOverHeaderAndUnsupportedCookieIsIgnored() {
        AppLocaleResolver resolver = new AppLocaleResolver();

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Accept-Language", "en");
        request.setCookies(new Cookie("lang", "kk"));
        assertThat(resolver.resolveLocale(request).getLanguage()).isEqualTo("kk");

        MockHttpServletRequest tampered = new MockHttpServletRequest();
        tampered.addHeader("Accept-Language", "en");
        tampered.setCookies(new Cookie("lang", "de"));
        assertThat(resolver.resolveLocale(tampered).getLanguage()).isEqualTo("en");

        assertThat(resolver.resolveLocale(new MockHttpServletRequest()).getLanguage()).isEqualTo("ru");
    }

    @Test
    void settingTheLocaleWritesAYearLongCookie() {
        AppLocaleResolver resolver = new AppLocaleResolver();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        resolver.setLocale(request, response, Locale.forLanguageTag("kk"));

        assertThat(resolver.resolveLocale(request).getLanguage()).isEqualTo("kk"); // same request sees it
        String cookie = response.getHeader("Set-Cookie");
        assertThat(cookie).startsWith("lang=kk").contains("Max-Age=31536000").contains("Path=/");
    }

    private static ResourceBundleMessageSource messageSource() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("i18n/messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        return source;
    }
}
