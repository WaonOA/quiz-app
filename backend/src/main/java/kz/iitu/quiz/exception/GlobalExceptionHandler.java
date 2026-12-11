package kz.iitu.quiz.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kz.iitu.quiz.config.UploadSizeLimitFilter;
import kz.iitu.quiz.i18n.Messages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Error pages in the user's language. Business exceptions carry a message key ({@link MessageCode});
 * anything else gets a generic text so internal details never reach the page.
 */
@Slf4j
@ControllerAdvice(basePackages = "kz.iitu.quiz.controller")
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private static final Pattern QUIZ_UPDATE = Pattern.compile("^/quizzes/(\\d+)$");

    private final Messages messages;

    @ExceptionHandler({NotFoundException.class, NoResourceFoundException.class, MethodArgumentTypeMismatchException.class})
    public ModelAndView notFound(Exception ex, HttpServletResponse response) {
        return page("error/404", HttpStatus.NOT_FOUND, message(ex, "error.404.text"), response);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ModelAndView forbidden(AccessDeniedException ex, HttpServletResponse response) {
        return page("error/403", HttpStatus.FORBIDDEN, message(ex, "error.403.text"), response);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ModelAndView conflict(IllegalStateException ex, HttpServletResponse response) {
        if (!(ex instanceof MessageCode)) {
            log.error("Unexpected state", ex);
        }
        return page("error", HttpStatus.CONFLICT, message(ex, "error.generic.text"), response);
    }

    /**
     * Upload larger than spring.servlet.multipart limits. The multipart body could not be parsed, so the form
     * can't be re-rendered: go back to the quiz builder with a message instead of an error page.
     * (Usually {@code UploadSizeLimitFilter} already handled this before Spring Security.)
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String uploadTooLarge(HttpServletRequest request) {
        Matcher m = QUIZ_UPDATE.matcher(request.getRequestURI().substring(request.getContextPath().length()));
        return "redirect:" + UploadSizeLimitFilter.redirectTarget(m.matches() ? m.group(1) : null)
                + "?" + UploadSizeLimitFilter.ERROR_PARAM + "=size";
    }

    private String message(Exception ex, String fallbackKey) {
        return ex instanceof MessageCode coded ? messages.get(coded) : messages.get(fallbackKey);
    }

    private ModelAndView page(String view, HttpStatus status, String message, HttpServletResponse response) {
        response.setStatus(status.value());
        ModelAndView mav = new ModelAndView(view);
        mav.setStatus(status);
        mav.addObject("status", status.value());
        mav.addObject("message", message);
        return mav;
    }
}
