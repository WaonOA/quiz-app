package kz.iitu.quiz.service.word;

import kz.iitu.quiz.dto.WordImportDto;
import kz.iitu.quiz.entity.QuestionType;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.util.regex.Pattern.*;

/**
 * Finds questions and definitions in the lines of a document by their usual shape. There is no artificial
 * intelligence here: what is not written as a question or as "term — definition" is skipped.
 */
final class WordParser {

    static final int MAX_QUESTIONS = 200;
    static final int MAX_CARDS = 500;
    private static final int MAX_OPTIONS = 6;
    private static final int MAX_TERM = 200;
    private static final int MAX_DEFINITION = 500;
    private static final int MAX_QUESTION_TEXT = 1000;
    /** A longer line after a question is an explanation, not an answer. */
    private static final int MAX_PLAIN_ANSWER = 200;

    private static final String LATIN = "ABCDEFGH";
    private static final String CYRILLIC = "АБВГДЕЖЗ";
    private static final String LETTERS = "A-Ha-hА-Еа-еӘә";
    private static final int WORDS = CASE_INSENSITIVE | UNICODE_CASE | UNICODE_CHARACTER_CLASS;

    private static final Pattern NUMBERED = compile(
            "^(?:(?:вопрос|сұрақ|question|задание|тапсырма)\\s*)?№?\\s*(\\d{1,3})(?:\\s*[.)\\]:](?!\\d)|$)\\s*(.*)$", WORDS);
    private static final Pattern LETTERED = compile("^([" + LETTERS + "])\\s*[.)]\\s*(.+)$");
    private static final Pattern BULLET = compile("^[•●▪◦○□☐·\\-–—]\\s+(.+)$");
    private static final Pattern RIGHT_BEFORE = compile("^[*+✓✔☑☒]\\s*(?=\\S)");
    private static final Pattern RIGHT_AFTER = compile(
            "\\s*(?:\\*|\\s\\+|[✓✔☑]|\\((?:верно|правильно|правильный ответ|верный ответ|correct|right|дұрыс|дұрыс жауап)\\))[.;]?$", WORDS);
    private static final Pattern INLINE = compile("(?<!\\S)[*+]?([" + LETTERS + "])\\)\\s*(?=\\S)");

    private static final Pattern ANSWER = compile(
            "^(?:(?:правильн|верн)\\w*\\s+)?ответы?\\s*[:–—-]\\s*(.+)$"
                    + "|^(?:(?:correct|right)\\s+)?answers?\\s*[:–—-]\\s*(.+)$"
                    + "|^(?:дұрыс\\s+)?жауа(?:п|бы|птар|птары)\\s*[:–—-]\\s*(.+)$", WORDS);
    private static final Pattern EXPLANATION = compile(
            "^(?:пояснение|объяснение|комментарий|explanation|түсініктеме|түсіндірме)\\s*[:–—-]\\s*(.+)$", WORDS);
    private static final Pattern KEY_WORD = compile("^(?:ключи?|ответы|answers|key|answer key|жауаптар\\w*)\\s*[:–—-]?\\s*", WORDS);
    private static final Pattern KEY_PAIR = compile("(\\d{1,3})\\s*[-–—.):]?\\s*([" + LETTERS + "]"
            + "(?:(?:\\s*,\\s*|\\s+(?:и|and|және)\\s+)[" + LETTERS + "](?![\\p{L}\\d]))*)(?![\\p{L}\\d])[,;.]?\\s*");
    private static final Pattern REFERENCE = compile("^([" + LETTERS + "]|\\d{1,2})[).]?$");
    private static final Pattern REFERENCE_WITH_TEXT = compile("^([" + LETTERS + "]|\\d{1,2})[).]\\s+\\S.*$");

    private static final Pattern DEFINITION = compile("^(.+?)(?:\\s*\\t+\\s*|\\s+(?:[–—-]|--|=)\\s+)(.+)$");
    private static final Pattern ENGLISH_DEFINITION = compile(
            "^(?:(?:An?|The)\\s+)?(?!(?:It|This|That|These|Those|There|He|She|They|We|You|What|Which|Who|Here)\\b)"
                    + "(\\p{Lu}[\\p{L}\\d+#.\\- ]{0,50}?|(?<=An? )[\\p{L}\\d+#.\\- ]{1,50}?)\\s+(?:is|are)\\s+((?:an?|the)\\s+.+)$");
    private static final Pattern IS = compile("^(?:это|бұл|is|means)\\s+", WORDS);
    private static final Pattern PRONOUN = compile("^(?:он|она|оно|они|я|мы|вы|ты|это|то|так|но|и|а|кто|что|ол|бұл|біз)\\b.*", WORDS);
    private static final Pattern SENTENCE_END = compile("(?<=[.!?])\\s+(?=[\\p{Lu}«\"])");
    private static final Pattern HEADER = compile("^(?:№|термин\\w*|слово|слова|понятие|term|word|сөз)$", WORDS);
    private static final Pattern ALL_OF_ABOVE = compile("^(?:все |всё |нет правильн|ни один|all of|none of|барлығы|барлық).*", WORDS);

    /** "Explain why…": a task for an open answer that has no question mark. */
    private static final Pattern TASK = compile("^(?:объясн|опиш|перечисл|назов|сравн|напиш|раскро|расскаж|докаж"
            + "|обоснуй|приведи|дайте |охарактериз|сформулир|поясни)[^\\s]*\\s.+"
            + "|^(?:explain|describe|compare|list|name|write|define|discuss|give) (?![-–—:=]).+|.+(?:ңыз|ңіз)[.!]?$", WORDS);

    private static final Set<String> TRUE_WORDS = Set.of("true", "верно", "правда", "да", "истина", "дұрыс", "иә", "yes");
    private static final Set<String> FALSE_WORDS = Set.of("false", "неверно", "ложь", "нет", "бұрыс", "жоқ", "no", "қате");

    private enum Style { LETTER, NUMBER, BULLET, PLAIN }

    private record Answer(String label, String text, boolean starred, int marks) {
    }

    private static final class Block {
        /** Number in the document, for the answer key; 0 = none. */
        int number;
        int level;
        boolean automatic;
        /** Taken from the line before the options, which may be an ordinary heading. */
        boolean implicit;
        String text;
        Style style;
        final List<Answer> answers = new ArrayList<>();
        String given;
        String explanation = "";

        Block(String text) {
            this.text = text;
        }

        boolean asks() {
            return text.matches("(?s).*(?:[?:…]|\\.\\.\\.)$") || text.contains("__");
        }
    }

    /** Questions and ordinary lines in the order of the document; the answer key may come after all of them. */
    private final List<Object> blocks = new ArrayList<>();
    private final Map<Integer, String> key = new HashMap<>();
    private Block current;
    private String previous;
    private boolean afterBlank;

    private final Map<String, WordImportDto.Card> cards = new LinkedHashMap<>();
    private final Map<String, WordImportDto.Card> answers = new LinkedHashMap<>();
    private final Map<String, WordImportDto.Item> questions = new LinkedHashMap<>();

    private WordParser() {
    }

    static WordImportDto parse(List<WordLine> lines) {
        WordParser parser = new WordParser();
        lines.stream().flatMap(line -> splitInline(line).stream()).forEach(parser::accept);
        parser.close();
        for (Object block : parser.blocks) {
            if (block instanceof Block question) {
                parser.finish(question);
            } else {
                parser.define((String) block);
            }
        }
        return parser.result();
    }

    // ---------------------------------------------------------------- lines → blocks

    /** "1. Question? A) one B) two" on one line → three lines. */
    private static List<WordLine> splitInline(WordLine line) {
        if (line.cells() != null) {
            return List.of(line);
        }
        List<Integer> starts = new ArrayList<>();
        Matcher m = INLINE.matcher(line.text());
        while (m.find()) {
            String letter = m.group(1).toUpperCase(Locale.ROOT);
            boolean next = starts.isEmpty() ? "AА".contains(letter)
                    : LATIN.indexOf(letter) == starts.size() || CYRILLIC.indexOf(letter) == starts.size()
                    || "АӘБВГДЕ".indexOf(letter) == starts.size();
            if (next) {
                starts.add(m.start());
            }
        }
        if (starts.size() < 2) {
            return List.of(line);
        }
        List<WordLine> parts = new ArrayList<>();
        if (starts.get(0) > 0) {
            parts.add(line.part(0, starts.get(0)));
        }
        for (int i = 0; i < starts.size(); i++) {
            WordLine part = line.part(starts.get(i), i + 1 < starts.size() ? starts.get(i + 1) : line.text().length());
            parts.add(new WordLine(part.text(), part.marks(), null, null));
        }
        return parts;
    }

    private void accept(WordLine line) {
        if (line.cells() != null) {
            close();
            acceptRow(line.cells());
            return;
        }
        if (line.isBlank()) {
            afterBlank = true;
            return;
        }
        acceptText(line);
        afterBlank = false;
    }

    private void acceptRow(List<String> row) {
        List<String> cells = row;
        if (cells.size() == 3 && cells.get(0).matches("(?:№|\\d{1,3}[.)]?|)")) {
            cells = cells.subList(1, 3); // the first column only numbers the rows
        }
        if (cells.size() == 2) {
            if (!HEADER.matcher(cells.get(0)).matches()) {
                blocks.add(cells.get(0) + "\t" + cells.get(1));
            }
        } else {
            cells.stream().filter(c -> !c.isBlank()).forEach(blocks::add);
        }
    }

    private void acceptText(WordLine line) {
        String text = line.text();
        if (readKey(line)) {
            return;
        }
        Matcher answer = ANSWER.matcher(text);
        if (answer.matches()) {
            if (current != null) {
                current.given = first(answer);
            }
            return;
        }
        Matcher explanation = EXPLANATION.matcher(text);
        if (explanation.matches() && current != null) {
            current.explanation = cut(explanation.group(1), MAX_QUESTION_TEXT);
            return;
        }

        // The sign of the right answer stands before the letter or after it: "*B) Rome", "B) *Rome".
        Matcher star = RIGHT_BEFORE.matcher(text);
        boolean starred = star.find();
        if (starred) {
            text = text.substring(star.end());
        }
        WordLine.ListItem item = line.list();
        Matcher number = NUMBERED.matcher(text);
        Matcher letter = LETTERED.matcher(text);
        Matcher bullet = BULLET.matcher(text);
        if (item != null && item.kind() == WordLine.Kind.NUMBER) {
            acceptNumber(line, item.ordinal(), text, item);
        } else if (item != null) {
            String alphabet = item.kind() == WordLine.Kind.CYRILLIC ? CYRILLIC : LATIN;
            boolean bulleted = item.kind() == WordLine.Kind.BULLET;
            acceptOption(line, bulleted || item.ordinal() > 8 ? "" : alphabet.substring(item.ordinal() - 1, item.ordinal()),
                    text, starred, bulleted ? Style.BULLET : Style.LETTER);
        } else if (!starred && number.matches()) {
            acceptNumber(line, Integer.parseInt(number.group(1)), number.group(2), null);
        } else if (letter.matches()) {
            acceptOption(line, letter.group(1), letter.group(2), starred, Style.LETTER);
        } else if (starred) {
            acceptOption(line, "", text, true, Style.BULLET);
        } else if (bullet.matches()) {
            acceptOption(line, "", bullet.group(1), false, Style.BULLET);
        } else {
            acceptPlain(line, text);
        }
    }

    /** "1-B, 2-C, 3-A" or "1. B" after the questions. */
    private boolean readKey(WordLine line) {
        boolean automatic = line.list() != null && line.list().kind() == WordLine.Kind.NUMBER;
        String text = automatic ? line.list().ordinal() + ". " + line.text() : line.text();
        Matcher word = KEY_WORD.matcher(text);
        String rest = word.find() ? text.substring(word.end()) : text;
        Map<Integer, String> found = new LinkedHashMap<>();
        Matcher pair = KEY_PAIR.matcher(rest);
        int end = 0;
        while (pair.find() && pair.start() == end) {
            found.put(Integer.parseInt(pair.group(1)), pair.group(2));
            end = pair.end();
        }
        if (found.isEmpty() || end < rest.length()) {
            // "Answers" alone is the heading of a key.
            return word.reset().find() && rest.isBlank();
        }
        close();
        key.putAll(found);
        return true;
    }

    private void acceptNumber(WordLine line, int number, String text, WordLine.ListItem item) {
        boolean option = current != null && (item != null
                ? current.automatic && item.level() > current.level
                : current.number == 0 && !current.implicit && number == current.answers.size() + 1
                && (current.style == null || current.style == Style.NUMBER));
        if (option) {
            acceptOption(line, String.valueOf(number), text, false, Style.NUMBER);
            return;
        }
        close();
        current = new Block(text.strip());
        current.number = number;
        current.automatic = item != null;
        current.level = item == null ? 0 : item.level();
    }

    private void acceptOption(WordLine line, String label, String text, boolean starred, Style style) {
        if (current != null && afterBlank && !current.answers.isEmpty() && current.style != style) {
            close(); // another list after the question
        }
        if (current == null) {
            if (previous == null) {
                blocks.add(line.text());
                return;
            }
            // The line before was an ordinary one, but it has options: it may be the question.
            blocks.remove(blocks.size() - 1);
            current = new Block(previous);
            current.implicit = true;
        }
        current.style = current.style == null ? style : current.style;
        Matcher before = RIGHT_BEFORE.matcher(text);
        if (before.find()) {
            starred = true;
            text = text.substring(before.end());
        }
        Matcher after = RIGHT_AFTER.matcher(text);
        if (after.find() && after.start() > 0) {
            starred = true;
            text = text.substring(0, after.start());
        }
        current.answers.add(new Answer(label, cut(text.strip(), 500), starred, line.mainMarks()));
    }

    private void acceptPlain(WordLine line, String text) {
        boolean question = text.endsWith("?");
        if (current != null && current.text.isEmpty()) {
            current.text = text; // "Question 1" was on its own line
            return;
        }
        if (current != null && !question) {
            boolean first = current.answers.isEmpty() && (current.asks() || current.number > 0)
                    && (current.asks() || define(text, false) == null);
            boolean more = current.style == Style.PLAIN && !afterBlank;
            if (text.length() <= MAX_PLAIN_ANSWER && (first || more)) {
                acceptOption(line, "", text, false, Style.PLAIN);
                return;
            }
        }
        close();
        if (question) {
            current = new Block(text);
        } else {
            blocks.add(text);
            previous = text;
        }
    }

    private void close() {
        if (current != null) {
            blocks.add(current);
        }
        current = null;
        previous = null;
    }

    // ---------------------------------------------------------------- questions

    private void finish(Block q) {
        List<Answer> options = q.answers;
        if (options.size() >= 2) {
            Set<Integer> right = rightAnswers(q);
            // A heading with a list under it looks the same, so a question must ask, have letters or a right answer.
            if (!right.isEmpty() || (!q.implicit && (q.asks() || q.style == Style.LETTER))) {
                addChoice(q, options, right);
            } else {
                define(q.text);
                options.forEach(o -> define(o.text()));
            }
            return;
        }
        String given = q.given != null ? q.given : options.isEmpty() ? null : options.get(0).text();
        if (q.given == null && q.number > 0 && !q.asks() && TASK.matcher(q.text).matches()) {
            add(QuestionType.OPEN, q.text, q.explanation, 120, null, List.of(), false);
            return;
        }
        if (given == null) {
            if (!define(q.text) && q.text.endsWith("?")) {
                add(QuestionType.OPEN, q.text, q.explanation, 120, null, List.of(), false);
            }
            return;
        }
        if (q.given == null && define(given)) {
            return; // "What is Java?" followed by "Java — a language"
        }
        if (!q.asks() && q.given == null) {
            define(q.text);
            return;
        }
        if (given.length() > 100) {
            add(QuestionType.OPEN, q.text, q.explanation.isEmpty() ? given : q.explanation, 120, null, List.of(), false);
            return;
        }
        List<WordImportDto.Option> accepted = Arrays.stream(given.split("\\s*[/;]\\s*")).map(WordParser::withoutDot)
                .filter(s -> !s.isBlank()).limit(MAX_OPTIONS).map(s -> new WordImportDto.Option(s, false)).toList();
        if (!accepted.isEmpty()) {
            add(QuestionType.FILL_BLANK, q.text, q.explanation, 30, null, accepted, false);
            answerCard(accepted.get(0).text(), q.text);
        }
    }

    private void addChoice(Block q, List<Answer> all, Set<Integer> right) {
        // The editor has room for six answers: extra wrong ones are dropped.
        List<Integer> kept = new ArrayList<>(right.stream().limit(MAX_OPTIONS).toList());
        for (int i = 0; i < all.size() && kept.size() < MAX_OPTIONS; i++) {
            if (!right.contains(i)) {
                kept.add(i);
            }
        }
        Collections.sort(kept);
        if (kept.size() == 2 && right.size() == 1) {
            String a = normalize(all.get(kept.get(0)).text());
            String b = normalize(all.get(kept.get(1)).text());
            boolean straight = TRUE_WORDS.contains(a) && FALSE_WORDS.contains(b);
            if (straight || (TRUE_WORDS.contains(b) && FALSE_WORDS.contains(a))) {
                int correct = kept.indexOf(right.iterator().next());
                add(QuestionType.TRUE_FALSE, q.text, q.explanation, 30, straight ? correct : 1 - correct,
                        List.of(new WordImportDto.Option("True", false), new WordImportDto.Option("False", false)), false);
                return;
            }
        }
        boolean multiple = right.size() > 1;
        List<WordImportDto.Option> options = kept.stream()
                .map(i -> new WordImportDto.Option(all.get(i).text(), multiple && right.contains(i))).toList();
        Integer correct = right.size() == 1 ? Integer.valueOf(kept.indexOf(right.iterator().next())) : null;
        add(multiple ? QuestionType.MULTIPLE_CHOICE : QuestionType.SINGLE_CHOICE, q.text, q.explanation, 30, correct,
                options, false);
        if (correct != null) {
            answerCard(options.get(correct).text(), q.text);
        }
    }

    /** By a sign at the answer, the line "Answer: B", the key of the document or the formatting, in this order. */
    private Set<Integer> rightAnswers(Block q) {
        Set<Integer> right = new TreeSet<>();
        for (int i = 0; i < q.answers.size(); i++) {
            if (q.answers.get(i).starred()) {
                right.add(i);
            }
        }
        if (!right.isEmpty() && right.size() < q.answers.size()) {
            return right; // a star at every answer is only a bullet
        }
        right = references(q, q.given);
        if (right.isEmpty() && q.number > 0) {
            right = references(q, key.get(q.number));
        }
        for (int mark : WordLine.MARKS) {
            if (right.isEmpty()) {
                for (int i = 0; i < q.answers.size(); i++) {
                    if ((q.answers.get(i).marks() & mark) != 0) {
                        right.add(i);
                    }
                }
                if (right.size() == q.answers.size()) {
                    right.clear();
                }
            }
        }
        return right;
    }

    private static Set<Integer> references(Block q, String given) {
        Set<Integer> found = new TreeSet<>();
        if (given == null) {
            return found;
        }
        for (int i = 0; i < q.answers.size(); i++) {
            if (normalize(q.answers.get(i).text()).equals(normalize(given))) {
                return new TreeSet<>(Set.of(i));
            }
        }
        Matcher withText = REFERENCE_WITH_TEXT.matcher(given);
        String[] labels = withText.matches() ? new String[]{withText.group(1)}
                : given.split("\\s*[,;.]\\s*|\\s+(?:и|and|және)\\s+|\\s+");
        for (String label : labels) {
            Matcher m = REFERENCE.matcher(label);
            int index = m.matches() ? indexOf(q, m.group(1)) : -1;
            if (index < 0) {
                return new TreeSet<>();
            }
            found.add(index);
        }
        return found;
    }

    private static int indexOf(Block q, String label) {
        if (Character.isDigit(label.charAt(0))) {
            int index = Integer.parseInt(label) - 1;
            return index < q.answers.size() ? index : -1;
        }
        for (int i = 0; i < q.answers.size(); i++) {
            if (q.answers.get(i).label().equalsIgnoreCase(label)) {
                return i;
            }
        }
        // Latin "B" and Cyrillic "В" look the same and are often mixed up.
        for (int i = 0; i < q.answers.size(); i++) {
            if (!q.answers.get(i).label().isEmpty() && latin(q.answers.get(i).label()).equals(latin(label))) {
                return i;
            }
        }
        if (q.answers.stream().allMatch(a -> a.label().isEmpty())) {
            String letter = label.toUpperCase(Locale.ROOT);
            int index = Math.max(LATIN.indexOf(letter), CYRILLIC.indexOf(letter));
            return index < q.answers.size() ? index : -1;
        }
        return -1;
    }

    private static String latin(String letter) {
        return letter.toUpperCase(Locale.ROOT).replace('А', 'A').replace('В', 'B').replace('С', 'C').replace('Е', 'E');
    }

    private void add(QuestionType type, String text, String explanation, int seconds, Integer correct,
                     List<WordImportDto.Option> options, boolean fromCard) {
        if (!text.isBlank() && text.length() <= MAX_QUESTION_TEXT && questions.size() < MAX_QUESTIONS) {
            questions.putIfAbsent(normalize(text), new WordImportDto.Item(type, text, explanation, seconds, correct,
                    options, fromCard));
        }
    }

    // ---------------------------------------------------------------- definitions

    /** Takes "term — definition" out of an ordinary line or of the sentences of a paragraph. */
    private boolean define(String text) {
        String[] sentences = SENTENCE_END.split(text);
        boolean found = false;
        for (String sentence : sentences) {
            WordImportDto.Card card = define(sentence, sentences.length > 1);
            if (card != null && cards.size() < MAX_CARDS) {
                cards.putIfAbsent(normalize(card.term()), card);
                found = true;
            }
        }
        return found;
    }

    private static WordImportDto.Card define(String sentence, boolean prose) {
        Matcher m = DEFINITION.matcher(sentence);
        boolean english = false;
        if (!m.matches()) {
            m = ENGLISH_DEFINITION.matcher(sentence);
            english = true;
            if (!m.matches()) {
                return null;
            }
        }
        String left = m.group(1).strip().replaceAll("\\s+дегеніміз$", "").replaceAll("^[«\"](.+)[»\"]$", "$1");
        Matcher is = IS.matcher(m.group(2));
        boolean says = is.find();
        String right = withoutDot(says ? m.group(2).substring(is.end()) : m.group(2));
        if (left.endsWith("?")) {
            return card(right, left);
        }
        int words = left.split("\\s+").length;
        // In a paragraph a dash is mostly just a dash, so the rules there are stricter.
        if (words > (english ? 4 : prose && !says ? 3 : 7) || left.matches(".*[,:;]$")
                || (prose && PRONOUN.matcher(left).matches())) {
            return null;
        }
        return card(left, right);
    }

    private static WordImportDto.Card card(String term, String definition) {
        boolean good = term.length() <= MAX_TERM && definition.length() <= MAX_DEFINITION
                && term.codePoints().anyMatch(Character::isLetterOrDigit)
                && definition.codePoints().anyMatch(Character::isLetterOrDigit);
        return good ? new WordImportDto.Card(term, definition) : null;
    }

    /** The right answer of a question is a term, and the question describes it. */
    private void answerCard(String answer, String question) {
        WordImportDto.Card card = ALL_OF_ABOVE.matcher(answer).matches() ? null : card(answer, question);
        if (card != null) {
            answers.putIfAbsent(normalize(card.term()), card);
        }
    }

    private WordImportDto result() {
        List<WordImportDto.Card> defined = List.copyOf(cards.values());
        if (defined.size() >= 3) {
            defined.forEach(card -> addFromCard(card, defined));
        }
        answers.forEach((term, card) -> {
            if (cards.size() < MAX_CARDS) {
                cards.putIfAbsent(term, card);
            }
        });
        return new WordImportDto(List.copyOf(questions.values()), List.copyOf(cards.values()));
    }

    /** "Which term is it?" with the terms of the other definitions as wrong answers. */
    private void addFromCard(WordImportDto.Card card, List<WordImportDto.Card> all) {
        // The same file always gives the same questions.
        Random random = new Random(card.term().hashCode());
        List<String> others = new ArrayList<>(all.stream().filter(c -> c != card).map(WordImportDto.Card::term).toList());
        Collections.shuffle(others, random);
        List<WordImportDto.Option> options = new ArrayList<>(others.stream().limit(3)
                .map(t -> new WordImportDto.Option(t, false)).toList());
        int correct = random.nextInt(options.size() + 1);
        options.add(correct, new WordImportDto.Option(card.term(), false));
        add(QuestionType.SINGLE_CHOICE, card.definition(), "", 30, correct, options, true);
    }

    // ---------------------------------------------------------------- text

    private static String first(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) {
            if (m.group(i) != null) {
                return m.group(i).strip();
            }
        }
        return "";
    }

    private static String withoutDot(String text) {
        String clean = text.strip();
        return clean.endsWith(".") && !clean.endsWith("..") || clean.endsWith(";")
                ? clean.substring(0, clean.length() - 1).strip() : clean;
    }

    private static String normalize(String text) {
        return withoutDot(text).replaceAll("\\s+", " ").toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
