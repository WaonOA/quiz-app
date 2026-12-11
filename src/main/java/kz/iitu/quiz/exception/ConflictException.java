package kz.iitu.quiz.exception;

/** An action that isn't allowed in the current state (e.g. taking a quiz without questions). Rendered as a 409 page. */
public class ConflictException extends IllegalStateException implements MessageCode {

    private final transient Object[] args;

    public ConflictException(String code, Object... args) {
        super(code);
        this.args = args == null ? new Object[0] : args.clone();
    }

    @Override
    public String getCode() {
        return getMessage();
    }

    @Override
    public Object[] getArgs() {
        return args.clone();
    }
}
