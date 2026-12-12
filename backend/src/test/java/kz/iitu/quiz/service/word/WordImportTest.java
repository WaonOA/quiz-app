package kz.iitu.quiz.service.word;

import kz.iitu.quiz.dto.WordImportDto;
import kz.iitu.quiz.entity.QuestionType;
import kz.iitu.quiz.exception.InvalidFileException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WordImportTest {

    private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
    /** List 1: 1. / a) on two levels; list 2: bullets. */
    private static final String NUMBERING = "<w:numbering " + NS + ">"
            + "<w:abstractNum w:abstractNumId=\"0\"><w:lvl w:ilvl=\"0\"><w:numFmt w:val=\"decimal\"/></w:lvl>"
            + "<w:lvl w:ilvl=\"1\"><w:numFmt w:val=\"lowerLetter\"/></w:lvl></w:abstractNum>"
            + "<w:abstractNum w:abstractNumId=\"1\"><w:lvl w:ilvl=\"0\"><w:numFmt w:val=\"bullet\"/></w:lvl></w:abstractNum>"
            + "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"0\"/></w:num>"
            + "<w:num w:numId=\"2\"><w:abstractNumId w:val=\"1\"/></w:num></w:numbering>";

    private static byte[] zip(String document) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write(document.getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("word/numbering.xml"));
            zip.write(NUMBERING.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toByteArray();
    }

    private static String run(String text, String properties) {
        return "<w:r><w:rPr>" + properties + "</w:rPr><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
    }

    private static String p(String text) {
        return "<w:p>" + run(text, "") + "</w:p>";
    }

    private static String bold(String text) {
        return "<w:p>" + run(text, "<w:b/>") + "</w:p>";
    }

    private static String item(int list, int level, String content) {
        return "<w:p><w:pPr><w:numPr><w:ilvl w:val=\"" + level + "\"/><w:numId w:val=\"" + list + "\"/></w:numPr></w:pPr>"
                + content + "</w:p>";
    }

    private static WordImportDto read(String... body) {
        return WordParser.parse(WordReader.read(zip("<w:document " + NS + "><w:body>" + String.join("", body)
                + "</w:body></w:document>")));
    }

    private static WordImportDto lines(String... lines) {
        return read(List.of(lines).stream().map(WordImportTest::p).toArray(String[]::new));
    }

    private static String right(WordImportDto.Item q) {
        return q.options().get(q.correctIndex()).text();
    }

    @Test
    void theRightAnswerIsFoundByAnyUsualSign() {
        List<WordImportDto.Item> q = lines(
                "1. Столица Казахстана?", "А) Алматы", "Б) Астана*", "В) Шымкент", "",
                "2) 2 + 2 = ?", "a. 3", "b. 4", "c. 5", "Ответ: b", "Пояснение: Просто сложите.", "",
                "Вопрос 3. Чему равно 3 × 3?", "- 6", "+ 9", "- 12", "",
                "4. Какой язык самый старый?", "A) Java", "B) Fortran (верно)", "C) Go", "",
                "5. Кто создал Linux? A) Гейтс B) *Торвальдс C) Джобс", "",
                "6. Год основания Google?", "1998", "Ответ: 1998").questions();
        assertThat(q.subList(0, 5)).allMatch(x -> x.type() == QuestionType.SINGLE_CHOICE && x.options().size() == 3)
                .extracting(WordImportTest::right).containsExactly("Астана", "4", "9", "Fortran", "Торвальдс");
        assertThat(q.get(0).text()).isEqualTo("Столица Казахстана?");
        assertThat(q.get(1).explanation()).isEqualTo("Просто сложите.");
        assertThat(q.get(5).type()).isEqualTo(QuestionType.FILL_BLANK);
        assertThat(q.get(5).options().get(0).text()).isEqualTo("1998");
    }

    @Test
    void automaticListsAndFormattingOfWordAreUnderstood() {
        List<WordImportDto.Item> q = read(
                item(1, 0, run("Самая длинная река?", "<w:b/>")),
                item(1, 1, run("Волга", "<w:b/>")), item(1, 1, run("Нил", "<w:b/><w:highlight w:val=\"yellow\"/>")),
                item(1, 1, run("Обь", "<w:b/>")),
                item(1, 0, run("Чётные числа:", "")),
                item(1, 1, run("2", "<w:color w:val=\"FF0000\"/>")), item(1, 1, run("3", "")),
                item(1, 1, run("4", "<w:color w:val=\"FF0000\"/>")),
                p("Какая планета ближе к Солнцу?"), p("Земля"), bold("Меркурий"), p("Марс")).questions();
        assertThat(right(q.get(0))).isEqualTo("Нил");
        assertThat(q.get(1).type()).isEqualTo(QuestionType.MULTIPLE_CHOICE);
        assertThat(q.get(1).options()).extracting(WordImportDto.Option::correct).containsExactly(true, false, true);
        assertThat(right(q.get(2))).isEqualTo("Меркурий");
    }

    @Test
    void theKeyAtTheEndAnswersTheQuestions() {
        List<WordImportDto.Item> q = lines(
                "1. Первый?", "А) раз", "Б) два", "В) три",
                "2. Второй?", "А) раз", "Б) два", "В) три",
                "3. Третий?", "А) раз", "Б) два",
                "4. Без ответа?", "А) раз", "Б) два",
                "5. Несколько?", "А) раз", "Б) два", "В) три",
                "Ответы:", "1-В, 5 - А, В; 2-Б", "3. А").questions();
        assertThat(q).hasSize(5);
        assertThat(q.get(4).options()).extracting(WordImportDto.Option::correct).containsExactly(true, false, true);
        assertThat(q.subList(0, 3)).extracting(WordImportTest::right).containsExactly("три", "два", "раз");
        assertThat(q.get(3).correctIndex()).isNull(); // the teacher marks it in the editor
    }

    @Test
    void trueFalseAndQuestionsWithoutOptions() {
        List<WordImportDto.Item> q = lines("1. Земля плоская?", "А) Да", "Б) Нет", "Ответ: Б", "",
                "2. Что вы думаете о Java?", "", "3. Введение").questions();
        assertThat(q).hasSize(2);
        assertThat(q.get(0).type()).isEqualTo(QuestionType.TRUE_FALSE);
        assertThat(q.get(0).correctIndex()).isEqualTo(1);
        assertThat(q.get(1).type()).isEqualTo(QuestionType.OPEN);
    }

    @Test
    void numberedTasksWithoutAQuestionMarkAreOpenQuestions() {
        List<WordImportDto.Item> q = lines("1. Объясните, зачем нужен слой сервисов.", "Термины", "",
                "2. Describe the life of a bean.", "", "3. Транзакцияны сипаттаңыз.", "", "4. Описание проекта.", "",
                "5. List — упорядоченная коллекция", "", "Опишите себя.").questions();
        assertThat(q).extracting(WordImportDto.Item::type).containsOnly(QuestionType.OPEN);
        assertThat(q).extracting(WordImportDto.Item::text).containsExactly("Объясните, зачем нужен слой сервисов.",
                "Describe the life of a bean.", "Транзакцияны сипаттаңыз.");
    }

    @Test
    void definitionsBecomeCardsAndQuestions() {
        WordImportDto result = lines("Глава 1. Основы",
                "Компилятор — это программа, которая переводит код. Он работает быстро — и это хорошо.",
                "Класс - шаблон для объектов", "Объект\tэкземпляр класса",
                "Polymorphism is the ability to take many forms.", "Он пришёл вчера, и всё.");
        assertThat(result.cards()).containsExactly(
                new WordImportDto.Card("Компилятор", "программа, которая переводит код"),
                new WordImportDto.Card("Класс", "шаблон для объектов"),
                new WordImportDto.Card("Объект", "экземпляр класса"),
                new WordImportDto.Card("Polymorphism", "the ability to take many forms"));
        assertThat(result.questions()).hasSize(4).allMatch(q -> q.fromCard() && q.options().size() == 4);
        assertThat(result.questions().get(1).text()).isEqualTo("шаблон для объектов");
        assertThat(right(result.questions().get(1))).isEqualTo("Класс");
    }

    @Test
    void aTableOfWordsIsASetOfCardsAndAQuestionGivesACardToo() {
        String table = "<w:tbl>" + row("№", "Слово", "Перевод") + row("1", "cat", "кот") + row("2", "dog", "пёс") + "</w:tbl>";
        WordImportDto result = read(table, p("Столица Франции?"), p("А) Рим"), p("Б) *Париж"));
        assertThat(result.cards()).containsExactly(new WordImportDto.Card("cat", "кот"), new WordImportDto.Card("dog", "пёс"),
                new WordImportDto.Card("Париж", "Столица Франции?"));
        assertThat(result.questions()).hasSize(1); // two words are too few for questions
    }

    private static String row(String... cells) {
        return "<w:tr>" + String.join("", List.of(cells).stream().map(c -> "<w:tc>" + p(c) + "</w:tc>").toList()) + "</w:tr>";
    }

    @Test
    void headingsWithListsAreNotQuestions() {
        WordImportDto result = read(p("Преимущества Java"), item(2, 0, run("быстрая", "")), item(2, 0, run("надёжная", "")),
                p("А. С. Пушкин родился в Москве."));
        assertThat(result.questions()).isEmpty();
        assertThat(result.cards()).isEmpty();
    }

    @Test
    void onlyARealDocxIsRead() {
        assertThatThrownBy(() -> WordReader.read("hello".getBytes())).isInstanceOf(InvalidFileException.class)
                .hasMessage("validation.word.invalid");
        assertThatThrownBy(() -> WordReader.read(new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0}))
                .hasMessage("validation.word.old");
        assertThatThrownBy(() -> WordReader.read(zip("<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///c:/secret\">]><x>&e;</x>")))
                .hasMessage("validation.word.invalid");
        assertThatThrownBy(() -> WordReader.read(zip("<x>" + " ".repeat(WordReader.MAX_XML_BYTES) + "</x>")))
                .hasMessage("validation.word.tooLarge");
    }
}
