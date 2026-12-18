package kz.iitu.quiz.api.me;

/** Blank text clears a field; {@code cover} null means the default cover. */
public record UpdateProfileRequest(String status, String bio, String cover) {
}
