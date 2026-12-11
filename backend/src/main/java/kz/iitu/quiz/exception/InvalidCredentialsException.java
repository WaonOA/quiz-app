package kz.iitu.quiz.exception;

/** Wrong email or password (never says which). Answered with 401 by the API. */
public class InvalidCredentialsException extends RuntimeException implements MessageCode {

    public static final String CODE = "auth.login.error";

    public InvalidCredentialsException() {
        super(CODE);
    }

    @Override
    public String getCode() {
        return CODE;
    }

    @Override
    public Object[] getArgs() {
        return new Object[0];
    }
}
