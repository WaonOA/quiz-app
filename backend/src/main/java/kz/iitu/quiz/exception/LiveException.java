package kz.iitu.quiz.exception;

/** A Live-session action that isn't allowed in the current state; sent to the user as a {@code live.error.*} code. */
public class LiveException extends ConflictException {

    public LiveException(String code, Object... args) {
        super(code, args);
    }
}
