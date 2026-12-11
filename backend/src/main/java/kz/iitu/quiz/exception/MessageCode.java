package kz.iitu.quiz.exception;

/**
 * An error that carries a message key (from {@code i18n/messages*.properties}) and its arguments instead of
 * ready-made text, so it can be shown in the user's language. {@code getMessage()} returns the key (for logs).
 */
public interface MessageCode {

    String getCode();

    Object[] getArgs();
}
