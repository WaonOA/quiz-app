package kz.iitu.quiz.api.error;

import jakarta.validation.ConstraintViolation;
import kz.iitu.quiz.exception.AccessDeniedException;
import kz.iitu.quiz.exception.FormValidationException;
import kz.iitu.quiz.exception.InvalidCredentialsException;
import kz.iitu.quiz.exception.InvalidFileException;
import kz.iitu.quiz.exception.MessageCode;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.security.InvalidTokenException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Turns exceptions thrown by API controllers into {@link ApiError} JSON. */
@Slf4j
@RestControllerAdvice(basePackages = "kz.iitu.quiz.api")
public class ApiExceptionHandler {

    static final String FIX_FIELDS = "validation.form.fixFields";
    static final int MAX_IMAGE_MB = 5;

    @ExceptionHandler({NotFoundException.class, NoResourceFoundException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> notFound(Exception ex) {
        return respond(HttpStatus.NOT_FOUND, ex, "error.404.text");
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiError> invalidCredentials(InvalidCredentialsException ex) {
        return respond(HttpStatus.UNAUTHORIZED, ex, InvalidCredentialsException.CODE);
    }

    @ExceptionHandler(InvalidTokenException.class)
    public ResponseEntity<ApiError> invalidToken(InvalidTokenException ex) {
        return respond(HttpStatus.UNAUTHORIZED, ex, InvalidTokenException.CODE);
    }

    @ExceptionHandler({AccessDeniedException.class, org.springframework.security.access.AccessDeniedException.class})
    public ResponseEntity<ApiError> forbidden(Exception ex) {
        return respond(HttpStatus.FORBIDDEN, ex, "error.403.text");
    }

    @ExceptionHandler(FormValidationException.class)
    public ResponseEntity<ApiError> formValidation(FormValidationException ex) {
        List<ApiError.FieldError> fields = ex.getErrors().stream()
                .map(e -> new ApiError.FieldError(e.field(), e.code(), ApiError.toList(e.args())))
                .toList();
        return ResponseEntity.badRequest().body(ApiError.withFields(HttpStatus.BAD_REQUEST, FIX_FIELDS, fields));
    }

    /** Bean Validation on @RequestBody / @ModelAttribute (MethodArgumentNotValidException is a BindException). */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiError> beanValidation(BindException ex) {
        List<ApiError.FieldError> fields = new ArrayList<>();
        for (ObjectError error : ex.getBindingResult().getAllErrors()) {
            String field = error instanceof org.springframework.validation.FieldError fe ? fe.getField() : null;
            fields.add(new ApiError.FieldError(field, messageKey(error), constraintArgs(error)));
        }
        return ResponseEntity.badRequest().body(ApiError.withFields(HttpStatus.BAD_REQUEST, FIX_FIELDS, fields));
    }

    @ExceptionHandler({InvalidFileException.class, HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class, MissingServletRequestPartException.class})
    public ResponseEntity<ApiError> badRequest(Exception ex) {
        return respond(HttpStatus.BAD_REQUEST, ex, "error.generic.text");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> methodNotAllowed(Exception ex) {
        return respond(HttpStatus.METHOD_NOT_ALLOWED, ex, "error.404.text");
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiError> conflict(IllegalStateException ex) {
        if (isSizeLimit(ex)) {
            return uploadTooLarge();
        }
        if (!(ex instanceof MessageCode)) {
            log.error("Unexpected state", ex);
        }
        return respond(HttpStatus.CONFLICT, ex, "error.generic.text");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> uploadTooLarge() {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(ApiError.of(HttpStatus.PAYLOAD_TOO_LARGE, "quiz.builder.uploadTooLarge", MAX_IMAGE_MB));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> unexpected(Exception ex) {
        if (isSizeLimit(ex)) {
            return uploadTooLarge(); // Tomcat reports multipart limits with its own exception types
        }
        log.error("Unexpected API error", ex);
        return ResponseEntity.internalServerError()
                .body(ApiError.of(HttpStatus.INTERNAL_SERVER_ERROR, "error.generic.text"));
    }

    private static ResponseEntity<ApiError> respond(HttpStatus status, Exception ex, String fallbackKey) {
        ApiError body = ex instanceof MessageCode coded
                ? ApiError.of(status, coded.getCode(), coded.getArgs())
                : ApiError.of(status, fallbackKey);
        return ResponseEntity.status(status).body(body);
    }

    /** "{validation.title.required}" → "validation.title.required"; falls back to the error code. */
    private static String messageKey(ObjectError error) {
        String template = null;
        if (error.contains(ConstraintViolation.class)) {
            template = error.unwrap(ConstraintViolation.class).getMessageTemplate();
        }
        if (template == null) {
            template = error.getDefaultMessage();
        }
        if (template != null && template.startsWith("{") && template.endsWith("}")) {
            return template.substring(1, template.length() - 1);
        }
        return template != null ? template : error.getCode();
    }

    private static List<Object> constraintArgs(ObjectError error) {
        if (!error.contains(ConstraintViolation.class)) {
            return List.of();
        }
        Map<String, Object> attrs = error.unwrap(ConstraintViolation.class).getConstraintDescriptor().getAttributes();
        List<Object> args = new ArrayList<>();
        for (String name : List.of("min", "max", "value")) {
            if (attrs.containsKey(name)) {
                args.add(attrs.get(name));
            }
        }
        return args;
    }

    /** Upload size errors come wrapped differently by Tomcat and Spring; find one anywhere in the cause chain. */
    private static boolean isSizeLimit(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            String name = t.getClass().getSimpleName();
            if (name.contains("SizeLimitExceeded") || name.contains("SizeException")
                    || name.equals("MaxUploadSizeExceededException")) {
                return true;
            }
        }
        return false;
    }
}
