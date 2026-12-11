package kz.iitu.quiz.exception;

import lombok.Getter;

import java.util.List;

/**
 * Business validation failure shown on a form. Each error is a message key + arguments; an error with
 * {@code field == null} is a global error. Controllers pass them to the BindingResult, which resolves the keys
 * through the MessageSource in the user's language.
 */
@Getter
public class FormValidationException extends RuntimeException {

    public record FieldMessage(String field, String code, Object... args) {
    }

    private final List<FieldMessage> errors;

    public FormValidationException(String field, String code, Object... args) {
        this(List.of(new FieldMessage(field, code, args)));
    }

    public FormValidationException(List<FieldMessage> errors) {
        super(String.join("; ", errors.stream().map(FieldMessage::code).toList()));
        this.errors = List.copyOf(errors);
    }

    /** Field of the first error (convenience for single-error cases). */
    public String getField() {
        return errors.isEmpty() ? null : errors.get(0).field();
    }

    /** Message key of the first error. */
    public String getCode() {
        return errors.isEmpty() ? null : errors.get(0).code();
    }
}
