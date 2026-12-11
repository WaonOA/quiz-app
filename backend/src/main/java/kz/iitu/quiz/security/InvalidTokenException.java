package kz.iitu.quiz.security;

import kz.iitu.quiz.exception.MessageCode;

/** A refresh token is unknown, expired, revoked or reused. Answered with 401 {@code auth.token.invalid}. */
public class InvalidTokenException extends RuntimeException implements MessageCode {

    public static final String CODE = "auth.token.invalid";

    public InvalidTokenException() {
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
