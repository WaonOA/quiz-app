package kz.iitu.quiz.service.word;

import java.util.List;

/**
 * One line of a Word file.
 *
 * @param marks  formatting of every character, bits {@link #HIGHLIGHT}…{@link #BOLD}
 * @param list   automatic list numbering, null for an ordinary line (Word does not keep "1." or "a)" in the text)
 * @param cells  a table row; the other fields are then empty
 */
record WordLine(String text, int[] marks, ListItem list, List<String> cells) {

    static final int HIGHLIGHT = 1;
    static final int COLOR = 2;
    static final int UNDERLINE = 4;
    static final int BOLD = 8;
    static final int[] MARKS = {HIGHLIGHT, COLOR, UNDERLINE, BOLD};

    enum Kind { NUMBER, LATIN, CYRILLIC, BULLET }

    record ListItem(Kind kind, int level, int ordinal) {
    }

    static WordLine row(List<String> cells) {
        return new WordLine("", new int[0], null, cells);
    }

    /** A part of the line without the spaces around it; the list marker stays only with the beginning. */
    WordLine part(int from, int to) {
        boolean first = from == 0;
        while (from < to && Character.isWhitespace(text.charAt(from))) {
            from++;
        }
        while (to > from && Character.isWhitespace(text.charAt(to - 1))) {
            to--;
        }
        return new WordLine(text.substring(from, to), java.util.Arrays.copyOfRange(marks, from, to),
                first ? list : null, null);
    }

    /** Formatting that covers most of the line. */
    int mainMarks() {
        int result = 0;
        for (int mark : MARKS) {
            int letters = 0;
            int marked = 0;
            for (int i = 0; i < text.length(); i++) {
                if (!Character.isWhitespace(text.charAt(i))) {
                    letters++;
                    marked += (marks[i] & mark) != 0 ? 1 : 0;
                }
            }
            if (letters > 0 && marked * 10 >= letters * 6) {
                result |= mark;
            }
        }
        return result;
    }

    boolean isBlank() {
        return cells == null && text.isBlank();
    }
}
