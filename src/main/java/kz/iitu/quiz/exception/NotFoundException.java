package kz.iitu.quiz.exception;

/** Something doesn't exist (or isn't visible to the user). Rendered as a 404 page. */
public class NotFoundException extends RuntimeException implements MessageCode {

    private final transient Object[] args;

    public NotFoundException(String code, Object... args) {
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
