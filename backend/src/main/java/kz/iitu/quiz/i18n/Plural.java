package kz.iitu.quiz.i18n;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Numbers with the right noun form, for templates: {@code ${@plural.of('plural.questions', 5)}}.
 * Every plural key has three forms in every language file: {@code .one}, {@code .few}, {@code .many}.
 * <ul>
 *     <li>Russian: 1, 21, 101 → one («вопрос»); 2–4, 22–24 → few («вопроса»); 0, 5–20, 25… → many («вопросов»);</li>
 *     <li>English: 1 → one, everything else → many;</li>
 *     <li>Kazakh: nouns after a numeral never take a plural ending («5 сұрақ»), so all forms are the same text;
 *         1 → one, everything else → many.</li>
 * </ul>
 * The same rules are implemented in {@code static/js/i18n.js} for client-side text.
 */
@Component("plural")
public class Plural {

    private final MessageSource messageSource;

    public Plural(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    public String of(String key, long n) {
        Locale locale = LocaleContextHolder.getLocale();
        return messageSource.getMessage(key + "." + form(locale.getLanguage(), n), new Object[]{n}, locale);
    }

    /** "45 sec" under a minute, otherwise rounded minutes ("3 min"). */
    public String duration(long seconds) {
        return seconds < 60 ? of("plural.seconds", seconds) : of("plural.minutes", Math.round(seconds / 60.0));
    }

    static String form(String language, long n) {
        long abs = Math.abs(n);
        if ("ru".equals(language)) {
            long mod10 = abs % 10;
            long mod100 = abs % 100;
            if (mod10 == 1 && mod100 != 11) {
                return "one";
            }
            if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) {
                return "few";
            }
            return "many";
        }
        return abs == 1 ? "one" : "many";
    }
}
