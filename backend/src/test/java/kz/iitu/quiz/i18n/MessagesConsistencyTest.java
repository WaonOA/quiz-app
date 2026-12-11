package kz.iitu.quiz.i18n;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * All language files must have exactly the same keys, no empty values, the same {0}-style placeholders,
 * and every key referenced from templates, scripts and Java code must exist.
 */
class MessagesConsistencyTest {

    private static final Path I18N = Path.of("src/main/resources/i18n");
    private static final Pattern ARG = Pattern.compile("\\{(\\d+)}");

    /** Strings that look like keys but are not messages (JPA attribute paths). */
    private static final Set<String> NOT_KEYS = Set.of("quiz.category");

    private static Map<String, Properties> files;
    private static Properties base;

    @BeforeAll
    static void load() throws IOException {
        files = new TreeMap<>();
        try (Stream<Path> paths = Files.list(I18N)) {
            for (Path path : paths.filter(p -> p.getFileName().toString().matches("messages(_[a-z]{2})?\\.properties")).toList()) {
                Properties properties = new Properties();
                try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    properties.load(reader);
                }
                files.put(path.getFileName().toString(), properties);
            }
        }
        base = files.get("messages.properties");
    }

    @Test
    void everySupportedLanguageHasAFile() {
        assertThat(base).as("messages.properties (fallback)").isNotNull();
        for (SupportedLanguage language : SupportedLanguage.values()) {
            assertThat(files).containsKey("messages_" + language.getCode() + ".properties");
        }
        assertThat(files).doesNotContainKey("messages_kz.properties"); // kz is a country code, not a language
    }

    @Test
    void allFilesHaveTheSameKeys() {
        Set<String> expected = base.stringPropertyNames();
        assertThat(expected).isNotEmpty();
        files.forEach((name, properties) -> {
            Set<String> keys = properties.stringPropertyNames();
            assertThat(difference(expected, keys)).as("keys missing in %s", name).isEmpty();
            assertThat(difference(keys, expected)).as("keys only in %s (add them to every file)", name).isEmpty();
        });
    }

    @Test
    void noEmptyValues() {
        files.forEach((name, properties) -> properties.stringPropertyNames().forEach(key ->
                assertThat(properties.getProperty(key).trim()).as("%s in %s", key, name).isNotEmpty()));
    }

    @Test
    void fallbackIsTheEnglishFile() {
        Properties en = files.get("messages_en.properties");
        base.stringPropertyNames().forEach(key ->
                assertThat(base.getProperty(key)).as("messages.properties vs messages_en.properties: %s", key)
                        .isEqualTo(en.getProperty(key)));
    }

    /** An ASCII apostrophe silently disappears in MessageFormat patterns; texts use ’ instead. */
    @Test
    void noAsciiApostrophes() {
        files.forEach((name, properties) -> properties.stringPropertyNames().forEach(key ->
                assertThat(properties.getProperty(key)).as("%s in %s", key, name).doesNotContain("'")));
    }

    @Test
    void placeholdersMatchTheFallback() {
        base.stringPropertyNames().forEach(key -> {
            Set<String> expected = args(base.getProperty(key));
            files.forEach((name, properties) ->
                    assertThat(args(properties.getProperty(key))).as("{n} placeholders of %s in %s", key, name)
                            .isEqualTo(expected));
        });
    }

    @Test
    void pluralKeysHaveAllForms() {
        Set<String> plurals = base.stringPropertyNames().stream().filter(k -> k.startsWith("plural."))
                .map(k -> k.substring(0, k.lastIndexOf('.'))).collect(Collectors.toSet());
        assertThat(plurals).isNotEmpty();
        for (String plural : plurals) {
            for (String form : List.of("one", "few", "many")) {
                assertThat(base.getProperty(plural + "." + form)).as(plural + "." + form).isNotNull();
            }
        }
    }

    /** Literal keys used in code: #{key} in templates, t('key') in scripts, "section.key" strings in Java. */
    @Test
    void everyReferencedKeyExists() throws IOException {
        Set<String> referenced = new TreeSet<>();
        collect(Path.of("src/main/resources/templates"), ".html", Pattern.compile("#\\{([a-zA-Z][\\w.]+)[}(]"), referenced);
        collect(Path.of("src/main/resources/static/js"), ".js", Pattern.compile("\\bt\\('([a-zA-Z][\\w.]+)'"), referenced);
        collect(Path.of("src/main/resources/static/js"), ".js", Pattern.compile("\\btp\\('([a-zA-Z][\\w.]+)'"), referenced);
        collect(Path.of("src/main/java"), ".java",
                Pattern.compile("\"((?:validation|error|live\\.error|dashboard|quiz|common|auth)\\.[a-zA-Z][\\w.]*[a-zA-Z])\""),
                referenced);
        collect(Path.of("src/main/java"), ".java", Pattern.compile("\\{(validation\\.[\\w.]+)}"), referenced);
        Set<String> keys = base.stringPropertyNames();
        Set<String> missing = referenced.stream()
                .filter(k -> !keys.contains(k))
                .filter(k -> !k.endsWith(".")) // dynamic prefix: 'enum.questionType.' + type
                .filter(k -> !NOT_KEYS.contains(k))
                .filter(k -> !keys.contains(k + ".one")) // tp('plural.x') → plural.x.one/few/many
                .filter(k -> keys.stream().noneMatch(existing -> existing.startsWith(k + "."))) // prefixes
                .collect(Collectors.toCollection(TreeSet::new));
        assertThat(referenced).hasSizeGreaterThan(20); // Java codes only now; Task 3 moves this check to the frontend
        assertThat(missing).as("keys used in code but missing in the message files").isEmpty();
    }

    private static void collect(Path root, String extension, Pattern pattern, Set<String> into) throws IOException {
        if (!Files.isDirectory(root)) return; // the server pages are gone; their keys live on in the frontend
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : paths.filter(p -> p.toString().endsWith(extension)).toList()) {
                Matcher m = pattern.matcher(Files.readString(path, StandardCharsets.UTF_8));
                while (m.find()) {
                    into.add(m.group(1));
                }
            }
        }
    }

    private static Set<String> args(String value) {
        Set<String> found = new TreeSet<>();
        Matcher m = ARG.matcher(value == null ? "" : value);
        while (m.find()) {
            found.add(m.group(1));
        }
        return found;
    }

    private static Set<String> difference(Set<String> a, Set<String> b) {
        Set<String> result = new TreeSet<>(a);
        result.removeAll(b);
        return result;
    }
}
