package kz.iitu.quiz.i18n;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Interface languages. Kazakh uses the ISO 639 language code {@code kk} ({@code KZ} is only the country code
 * and is shown in the switcher because that is what users recognise).
 * The native names are deliberately not translated: a language is always offered in its own language.
 */
public enum SupportedLanguage {

    RU("ru", "RU", "Русский"),
    KK("kk", "KZ", "Қазақша"),
    EN("en", "EN", "English");

    public static final SupportedLanguage DEFAULT = RU;

    private final String code;
    private final String shortLabel;
    private final String nativeName;
    private final Locale locale;

    SupportedLanguage(String code, String shortLabel, String nativeName) {
        this.code = code;
        this.shortLabel = shortLabel;
        this.nativeName = nativeName;
        this.locale = Locale.forLanguageTag(code);
    }

    public String getCode() {
        return code;
    }

    public String getShortLabel() {
        return shortLabel;
    }

    public String getNativeName() {
        return nativeName;
    }

    public Locale getLocale() {
        return locale;
    }

    /** {@code "kk"}, {@code "KK"}, {@code " ru "} → language; anything else (including {@code "kz"}) → empty. */
    public static Optional<SupportedLanguage> fromCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String normalized = code.trim().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(l -> l.code.equals(normalized)).findFirst();
    }

    public static Optional<SupportedLanguage> fromLocale(Locale locale) {
        return locale == null ? Optional.empty() : fromCode(locale.getLanguage());
    }

    /** The supported language of {@code locale}, or the default one. */
    public static SupportedLanguage of(Locale locale) {
        return fromLocale(locale).orElse(DEFAULT);
    }
}
