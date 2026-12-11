package kz.iitu.quiz.exception;

/** Uploaded file rejected (wrong type, too large, unreadable). */
public class InvalidFileException extends RuntimeException implements MessageCode {

    private final transient Object[] args;

    public InvalidFileException(String code, Object... args) {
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
