package kz.iitu.quiz.i18n;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import kz.iitu.quiz.dto.OptionView;
import kz.iitu.quiz.entity.QuestionType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Template helpers ({@code ${@i18n...}}): the language switcher, translated system texts that live in data
 * (demo categories, True/False answers) and the messages JavaScript needs ({@code window.I18N}).
 * User content (quiz titles, questions, answers, names) is never translated.
 */
@Slf4j
@Component("i18n")
public class I18nHelper {

    /** Keys exported to {@code window.I18N}: everything with a {@code .js.} segment plus these prefixes. */
    private static final List<String> JS_PREFIXES =
            List.of("plural.", "enum.questionType.", "live.error.", "common.answer.");

    private final MessageSource messageSource;
    private final List<String> jsKeys;
    private final Map<String, Map<String, String>> jsCache = new ConcurrentHashMap<>();

    public I18nHelper(MessageSource messageSource) {
        this.messageSource = messageSource;
        this.jsKeys = loadJsKeys();
    }

    // ---------------------------------------------------------------- language switcher

    public SupportedLanguage[] languages() {
        return SupportedLanguage.values();
    }

    public SupportedLanguage current() {
        return SupportedLanguage.of(LocaleContextHolder.getLocale());
    }

    /**
     * The current page (path and query string) with {@code lang} replaced. Error pages point back to the URL
     * that failed, not to {@code /error}.
     */
    public String switchUrl(String language) {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return "?lang=" + language;
        }
        String path = attribute(request, RequestDispatcher.ERROR_REQUEST_URI);
        String query = null;
        if (path == null) {
            path = attribute(request, RequestDispatcher.FORWARD_REQUEST_URI);
            query = attribute(request, RequestDispatcher.FORWARD_QUERY_STRING);
        }
        if (path == null) {
            path = request.getRequestURI();
            query = request.getQueryString();
        }
        String url = query == null || query.isEmpty() ? path : path + "?" + query;
        return UriComponentsBuilder.fromUriString(url).replaceQueryParam("lang", language).build().toUriString();
    }

    // ---------------------------------------------------------------- data with system texts

    /** Demo categories have a code and are translated; categories created by users are shown as they are. */
    /** One entry of the RU | KZ | EN switcher. */
    public record LanguageLink(String code, String shortLabel, String nativeName, String url, boolean active) {
    }

    /**
     * Ready-made switcher links. Thymeleaf evaluates href attributes in restricted mode (no bean calls with
     * request data there), so the URLs are built here and the template only reads plain properties.
     */
    public List<LanguageLink> switchLinks() {
        SupportedLanguage current = current();
        return java.util.Arrays.stream(SupportedLanguage.values())
                .map(l -> new LanguageLink(l.getCode(), l.getShortLabel(), l.getNativeName(), switchUrl(l.getCode()),
                        l == current))
                .toList();
    }

    public String category(String code, String name) {
        Locale locale = LocaleContextHolder.getLocale();
        if (code != null && !code.isBlank()) {
            return messageSource.getMessage("category." + code, null, name == null ? code : name, locale);
        }
        return name == null || name.isBlank() ? messageSource.getMessage("common.noCategory", null, locale) : name;
    }

    /** Text of an answer option: True/False answers are system texts in the user's language. */
    public String answerText(QuestionType type, OptionView option) {
        if (type == QuestionType.TRUE_FALSE) {
            return trueFalse("A".equals(option.letter()) ? 0 : 1);
        }
        return option.text();
    }

    /** "B. Paris" for lettered questions, "True" for True/False. */
    public String answerLabel(QuestionType type, OptionView option) {
        return type == QuestionType.TRUE_FALSE ? answerText(type, option) : option.letter() + ". " + option.text();
    }

    public List<String> answerLabels(QuestionType type, List<OptionView> options) {
        return options.stream().map(o -> answerLabel(type, o)).toList();
    }

    /** Index 0 is "True", 1 is "False" (the order QuizService stores them in). */
    public String trueFalse(int index) {
        return messageSource.getMessage(index == 0 ? "common.answer.true" : "common.answer.false", null,
                LocaleContextHolder.getLocale());
    }

    // ---------------------------------------------------------------- JavaScript

    /** Messages for {@code window.I18N} in the current language (raw patterns: {0} is filled in by i18n.js). */
    public Map<String, String> jsMessages() {
        Locale locale = LocaleContextHolder.getLocale();
        return jsCache.computeIfAbsent(SupportedLanguage.of(locale).getCode(), lang -> {
            Map<String, String> messages = new TreeMap<>();
            for (String key : jsKeys) {
                messages.put(key, messageSource.getMessage(key, null, key, locale));
            }
            return Collections.unmodifiableMap(messages);
        });
    }

    static boolean isJsKey(String key) {
        return key.contains(".js.") || JS_PREFIXES.stream().anyMatch(key::startsWith);
    }

    private static List<String> loadJsKeys() {
        Properties properties = new Properties();
        try {
            PropertiesLoaderUtils.fillProperties(properties,
                    new EncodedResource(new ClassPathResource("i18n/messages.properties"), StandardCharsets.UTF_8));
        } catch (IOException e) {
            log.warn("Could not read i18n/messages.properties: {}", e.getMessage());
        }
        return properties.stringPropertyNames().stream().filter(I18nHelper::isJsKey).sorted().toList();
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest() : null;
    }

    private static String attribute(HttpServletRequest request, String name) {
        return request.getAttribute(name) instanceof String value ? value : null;
    }
}
