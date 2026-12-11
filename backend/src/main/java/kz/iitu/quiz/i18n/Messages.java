package kz.iitu.quiz.i18n;

import kz.iitu.quiz.exception.MessageCode;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Resolves message keys in the current request's language. Services only throw keys + arguments;
 * controllers use this to turn them into text (e.g. flash messages after a redirect).
 */
@Component
public class Messages {

    private final MessageSource messageSource;

    public Messages(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    public String get(String code, Object... args) {
        return get(LocaleContextHolder.getLocale(), code, args);
    }

    public String get(MessageCode message) {
        return get(message.getCode(), message.getArgs());
    }

    /** Unknown keys come back as the key itself, so a missing translation is visible but never breaks a page. */
    public String get(Locale locale, String code, Object... args) {
        return messageSource.getMessage(code, args, code, locale);
    }
}
