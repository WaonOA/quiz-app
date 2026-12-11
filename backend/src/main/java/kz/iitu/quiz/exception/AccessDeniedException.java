package kz.iitu.quiz.exception;

/** Business-level access violation (e.g. editing someone else's quiz). Rendered as a 403 page. */
public class AccessDeniedException extends RuntimeException implements MessageCode {

    private final transient Object[] args;

    public AccessDeniedException(String code, Object... args) {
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
