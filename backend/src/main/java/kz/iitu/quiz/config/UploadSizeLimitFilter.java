package kz.iitu.quiz.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tomcat parses a multipart body on the first {@code getParameter()} call — which happens in Spring Security's
 * CsrfFilter, before Spring MVC. When an upload is over {@code spring.servlet.multipart.*} limits that call throws,
 * and the user would get a bare 413. This filter runs first and sends the teacher back to the quiz builder with
 * a readable message instead ({@code GlobalExceptionHandler} covers the same case if it ever reaches MVC).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class UploadSizeLimitFilter extends OncePerRequestFilter {

    public static final String ERROR_PARAM = "uploadError";
    private static final Pattern QUIZ_SAVE = Pattern.compile("^/quizzes(?:/(\\d+))?$");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String contentType = request.getContentType();
        // The REST API answers oversized uploads itself (ApiExceptionHandler, JSON 413).
        return request.getRequestURI().startsWith(request.getContextPath() + "/api/")
                || !"POST".equalsIgnoreCase(request.getMethod())
                || contentType == null
                || !contentType.toLowerCase(Locale.ROOT).startsWith("multipart/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Matcher m = QUIZ_SAVE.matcher(request.getRequestURI().substring(request.getContextPath().length()));
        if (m.matches()) {
            try {
                request.getParameterMap(); // forces multipart parsing here, where we can handle failures
            } catch (RuntimeException e) {
                if (!isSizeLimit(e)) {
                    throw e;
                }
                response.sendRedirect(request.getContextPath() + redirectTarget(m.group(1)) + "?" + ERROR_PARAM + "=size");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    public static String redirectTarget(String quizId) {
        return quizId == null ? "/quizzes/new" : "/quizzes/" + quizId + "/edit";
    }

    public static boolean isSizeLimit(Throwable e) {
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
