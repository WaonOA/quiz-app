package kz.iitu.quiz.i18n;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Helper check: finds visible text in templates that does not come from a message key.
 * <p>
 * Text is fine when an enclosing element replaces its body ({@code th:text}, {@code th:utext},
 * {@code th:replace}, ...) — that body is only prototype text for the static HTML. Attributes a user sees
 * ({@code placeholder}, {@code title}, {@code alt}, {@code aria-label}) must come from a {@code th:} attribute.
 * Deliberate exceptions (brand name, symbols) are listed in {@link #ALLOWED}.
 */
class TemplateHardcodedTextTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");

    /** Text that is the same in every language. */
    private static final Set<String> ALLOWED = Set.of("Quiz", "!", "PNG", "PIN", "×", "#", "/", "•", "%");

    private static final Set<String> VOID = Set.of("area", "base", "br", "col", "embed", "hr", "img", "input",
            "link", "meta", "source", "track", "wbr");
    private static final List<String> REPLACING = List.of("th:text", "th:utext", "th:replace", "th:insert",
            "th:remove", "sec:authentication");
    private static final List<String> VISIBLE_ATTRIBUTES = List.of("placeholder", "title", "alt", "aria-label");
    private static final Pattern LETTERS = Pattern.compile("[\\p{IsAlphabetic}]{2,}");
    private static final Pattern TAG = Pattern.compile("<(/?)([a-zA-Z][\\w:-]*)((?:[^>\"']|\"[^\"]*\"|'[^']*')*?)(/?)>", Pattern.DOTALL);
    private static final Pattern ATTRIBUTE = Pattern.compile("([\\w:-]+)\\s*=\\s*\"([^\"]*)\"");

    @Test
    void templatesHaveNoHardcodedText() throws IOException {
        List<String> problems = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(TEMPLATES)) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".html")).sorted().toList()) {
                problems.addAll(scan(TEMPLATES.relativize(path).toString(), Files.readString(path, StandardCharsets.UTF_8)));
            }
        }
        assertThat(problems).as("hardcoded text (use #{...} keys or add a deliberate exception)").isEmpty();
    }

    @Test
    void detectorFindsHardcodedText() {
        assertThat(scan("t.html", "<p>Hello world</p>")).hasSize(1);
        assertThat(scan("t.html", "<p th:text=\"#{x}\">Hello world</p>")).isEmpty();
        assertThat(scan("t.html", "<div th:text=\"#{x}\"><span>Nested prototype</span></div>")).isEmpty();
        assertThat(scan("t.html", "<input placeholder=\"Your name\">")).hasSize(1);
        assertThat(scan("t.html", "<input th:placeholder=\"#{x}\">")).isEmpty();
        assertThat(scan("t.html", "<script>const a = 'text';</script><!-- a comment -->")).isEmpty();
        assertThat(scan("t.html", "<a class=\"logo\"><span>!</span>Quiz</a>")).isEmpty();
    }

    static List<String> scan(String file, String html) {
        String source = html
                .replaceAll("(?s)<!--.*?-->", " ")
                .replaceAll("(?i)<!DOCTYPE[^>]*>", " ")
                .replaceAll("(?s)<script\\b[^>]*>.*?</script>", "<script></script>")
                .replaceAll("(?s)<style\\b[^>]*>.*?</style>", "<style></style>");
        List<String> problems = new ArrayList<>();
        Deque<Boolean> replaced = new ArrayDeque<>(); // per open element: does it (or a parent) replace its body?
        Matcher tag = TAG.matcher(source);
        int last = 0;
        while (tag.find()) {
            checkText(file, source.substring(last, tag.start()), !replaced.isEmpty() && replaced.peek(), problems);
            last = tag.end();
            String name = tag.group(2).toLowerCase(Locale.ROOT);
            if (name.startsWith("!")) {
                continue;
            }
            if (!tag.group(1).isEmpty()) { // closing tag
                if (!replaced.isEmpty()) {
                    replaced.pop();
                }
                continue;
            }
            Map<String, String> attributes = attributes(tag.group(3));
            checkAttributes(file, name, attributes, problems);
            boolean selfClosing = !tag.group(4).isEmpty() || VOID.contains(name);
            if (!selfClosing) {
                boolean parent = !replaced.isEmpty() && replaced.peek();
                replaced.push(parent || REPLACING.stream().anyMatch(attributes::containsKey));
            }
        }
        checkText(file, source.substring(last), false, problems);
        return problems;
    }

    private static void checkText(String file, String text, boolean replaced, List<String> problems) {
        String trimmed = text.trim().replaceAll("\\s+", " ");
        if (replaced || trimmed.isEmpty() || trimmed.contains("[[") || trimmed.contains("[(")) {
            return;
        }
        if (LETTERS.matcher(trimmed).find() && !ALLOWED.contains(trimmed)) {
            problems.add(file + ": text \"" + trimmed + "\"");
        }
    }

    private static void checkAttributes(String file, String tag, Map<String, String> attributes, List<String> problems) {
        for (String name : VISIBLE_ATTRIBUTES) {
            String value = attributes.get(name);
            if (value != null && LETTERS.matcher(value).find() && !ALLOWED.contains(value)
                    && !attributes.containsKey("th:" + name) && !attributes.containsKey("th:attr")) {
                problems.add(file + ": <" + tag + " " + name + "=\"" + value + "\">");
            }
        }
    }

    private static Map<String, String> attributes(String raw) {
        Map<String, String> attributes = new HashMap<>();
        Matcher m = ATTRIBUTE.matcher(raw);
        while (m.find()) {
            attributes.put(m.group(1).toLowerCase(Locale.ROOT), m.group(2));
        }
        // valueless attributes (sec:authorize is irrelevant; th:remove etc. always have values)
        return attributes;
    }
}
