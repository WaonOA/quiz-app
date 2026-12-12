package kz.iitu.quiz.service.word;

import kz.iitu.quiz.exception.InvalidFileException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Reads the lines of a .docx file: a zip archive with XML inside. Pictures are ignored. */
final class WordReader {

    /** A small archive may unpack into gigabytes. */
    static final int MAX_XML_BYTES = 10 * 1024 * 1024;
    /** No question or definition is longer; keeps the search in a line fast. */
    private static final int MAX_LINE = 5000;

    private final Map<String, WordLine.Kind> levelKinds = new HashMap<>();
    private final Map<String, Integer> counters = new HashMap<>();
    private final List<WordLine> lines = new ArrayList<>();

    private WordReader() {
    }

    static List<WordLine> read(byte[] file) {
        if (file.length > 3 && (file[0] & 0xFF) == 0xD0 && (file[1] & 0xFF) == 0xCF) {
            throw new InvalidFileException("validation.word.old");
        }
        Map<String, byte[]> parts = unzip(file);
        if (!parts.containsKey("word/document.xml")) {
            throw new InvalidFileException("validation.word.invalid");
        }
        WordReader reader = new WordReader();
        if (parts.containsKey("word/numbering.xml")) {
            reader.readNumbering(parse(parts.get("word/numbering.xml")).getDocumentElement());
        }
        for (Element body : children(parse(parts.get("word/document.xml")).getDocumentElement(), "body")) {
            reader.readBlocks(body);
        }
        return reader.lines;
    }

    private static Map<String, byte[]> unzip(byte[] file) {
        Map<String, byte[]> parts = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(file))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                if (entry.getName().equals("word/document.xml") || entry.getName().equals("word/numbering.xml")) {
                    byte[] xml = zip.readNBytes(MAX_XML_BYTES + 1);
                    if (xml.length > MAX_XML_BYTES) {
                        throw new InvalidFileException("validation.word.tooLarge");
                    }
                    parts.put(entry.getName(), xml);
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new InvalidFileException("validation.word.invalid");
        }
        return parts;
    }

    private static Document parse(byte[] xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            // No DTD means no external entities: the file cannot make the server read other files or addresses.
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(null);
            return builder.parse(new ByteArrayInputStream(xml));
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new InvalidFileException("validation.word.invalid");
        }
    }

    // ---------------------------------------------------------------- numbering

    private void readNumbering(Element root) {
        Map<String, Element> abstracts = new HashMap<>();
        children(root, "abstractNum").forEach(a -> abstracts.put(attr(a, "abstractNumId"), a));
        for (Element num : children(root, "num")) {
            Element definition = abstracts.get(child(num, "abstractNumId").map(a -> attr(a, "val")).orElse(""));
            if (definition == null) {
                continue;
            }
            for (Element level : children(definition, "lvl")) {
                String format = child(level, "numFmt").map(f -> attr(f, "val")).orElse("decimal");
                WordLine.Kind kind = switch (format) {
                    case "bullet" -> WordLine.Kind.BULLET;
                    case "lowerLetter", "upperLetter" -> WordLine.Kind.LATIN;
                    case "russianLower", "russianUpper" -> WordLine.Kind.CYRILLIC;
                    case "none" -> null;
                    default -> WordLine.Kind.NUMBER;
                };
                if (kind != null) {
                    levelKinds.put(attr(num, "numId") + "/" + attr(level, "ilvl"), kind);
                }
            }
        }
    }

    private WordLine.ListItem listItem(Element paragraph) {
        Element num = child(paragraph, "pPr").flatMap(p -> child(p, "numPr")).orElse(null);
        if (num == null) {
            return null;
        }
        String id = child(num, "numId").map(n -> attr(n, "val")).orElse("0");
        String level = child(num, "ilvl").map(n -> attr(n, "val")).orElse("0");
        WordLine.Kind kind = levelKinds.get(id + "/" + level);
        if (kind == null) {
            return null;
        }
        int depth = level.length() == 1 ? level.charAt(0) - '0' : 0;
        for (int deeper = depth + 1; deeper < 10; deeper++) {
            counters.remove(id + "/" + deeper);
        }
        return new WordLine.ListItem(kind, depth, counters.merge(id + "/" + level, 1, Integer::sum));
    }

    // ---------------------------------------------------------------- text

    private void readBlocks(Element parent) {
        for (Element block : children(parent, null)) {
            switch (block.getLocalName()) {
                case "p" -> readParagraph(block);
                case "tbl" -> readTable(block);
                case "sdt", "sdtContent", "customXml", "ins" -> readBlocks(block);
                default -> { }
            }
        }
    }

    private void readParagraph(Element paragraph) {
        Text text = new Text();
        text.read(paragraph);
        // An empty list item has no number in the document either.
        WordLine.ListItem item = text.chars.toString().isBlank() ? null : listItem(paragraph);
        WordLine whole = new WordLine(text.chars.toString(), text.marks.stream().mapToInt(i -> i).toArray(), item, null);
        int from = 0;
        for (int i = 0; i <= whole.text().length(); i++) {
            if (i == whole.text().length() || whole.text().charAt(i) == '\n') {
                lines.add(whole.part(from, Math.min(i, from + MAX_LINE)));
                from = i + 1;
            }
        }
    }

    private void readTable(Element table) {
        for (Element row : children(table, "tr")) {
            List<String> cells = new ArrayList<>();
            for (Element cell : children(row, "tc")) {
                Text text = new Text();
                for (Element paragraph : children(cell, "p")) {
                    text.read(paragraph);
                    text.add(' ', 0);
                }
                cells.add(text.chars.toString().strip().replaceAll("\\s+", " "));
            }
            lines.add(WordLine.row(cells));
        }
        lines.add(new WordLine("", new int[0], null, null));
    }

    /** Characters of a paragraph with their formatting. */
    private static final class Text {
        final StringBuilder chars = new StringBuilder();
        final List<Integer> marks = new ArrayList<>();

        void add(char c, int mark) {
            // A non-breaking space is a space for every rule below.
            chars.append(c == '\u00A0' ? ' ' : c);
            marks.add(mark);
        }

        void read(Element parent) {
            for (Element e : children(parent, null)) {
                switch (e.getLocalName()) {
                    case "r" -> readRun(e, child(e, "rPr").map(Text::marksOf).orElse(0));
                    // deleted text, and the second copy of the same content for old versions of Word
                    case "del", "moveFrom", "Fallback", "pPr", "txbxContent" -> { }
                    default -> read(e);
                }
            }
        }

        private void readRun(Element run, int mark) {
            for (Element e : children(run, null)) {
                switch (e.getLocalName()) {
                    case "t" -> e.getTextContent().chars().forEach(c -> add(c == '\n' ? ' ' : (char) c, mark));
                    case "tab" -> add('\t', mark);
                    case "br", "cr" -> add('\n', mark);
                    case "noBreakHyphen" -> add('-', mark);
                    default -> { }
                }
            }
        }

        private static int marksOf(Element properties) {
            int marks = 0;
            for (Element e : children(properties, null)) {
                String value = attr(e, "val");
                marks |= switch (e.getLocalName()) {
                    case "b" -> value.equals("0") || value.equals("false") || value.equals("off") ? 0 : WordLine.BOLD;
                    case "u" -> value.equals("none") ? 0 : WordLine.UNDERLINE;
                    case "highlight" -> value.equals("none") ? 0 : WordLine.HIGHLIGHT;
                    case "color" -> value.equals("auto") || value.equals("000000") ? 0 : WordLine.COLOR;
                    case "shd" -> Set.of("", "auto", "FFFFFF").contains(attr(e, "fill")) ? 0 : WordLine.HIGHLIGHT;
                    default -> 0;
                };
            }
            return marks;
        }
    }

    // ---------------------------------------------------------------- XML
    // Names are compared without the namespace: "strict" documents use another one.

    private static List<Element> children(Element parent, String name) {
        List<Element> result = new ArrayList<>();
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && (name == null || name.equals(e.getLocalName()))) {
                result.add(e);
            }
        }
        return result;
    }

    private static Optional<Element> child(Element parent, String name) {
        return children(parent, name).stream().findFirst();
    }

    private static String attr(Element element, String name) {
        return element.getAttributeNS(element.getNamespaceURI(), name);
    }
}
