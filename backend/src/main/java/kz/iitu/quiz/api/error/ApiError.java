package kz.iitu.quiz.api.error;

import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.List;

/**
 * Body of every API error. {@code code} and {@code fieldErrors[].code} are message keys; the client
 * translates them (frontend/src/i18n/*.json) and shows them in the user's language.
 */
public record ApiError(int status, String code, List<Object> args, List<FieldError> fieldErrors) {

    public record FieldError(String field, String code, List<Object> args) {
    }

    public static ApiError of(HttpStatus status, String code, Object... args) {
        return new ApiError(status.value(), code, toList(args), List.of());
    }

    public static ApiError withFields(HttpStatus status, String code, List<FieldError> fieldErrors) {
        return new ApiError(status.value(), code, List.of(), List.copyOf(fieldErrors));
    }

    static List<Object> toList(Object[] args) {
        return args == null ? List.of() : Arrays.asList(args.clone());
    }
}
