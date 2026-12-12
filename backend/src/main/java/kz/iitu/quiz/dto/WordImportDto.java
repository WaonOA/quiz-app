package kz.iitu.quiz.dto;

import kz.iitu.quiz.entity.QuestionType;

import java.util.List;

/** What was found in a Word file. Nothing is saved: the user checks it in the editor first. */
public record WordImportDto(List<Item> questions, List<Card> cards) {

    /**
     * A question in the shape of the quiz editor.
     *
     * @param correctIndex for single choice and true/false; null = the file does not say which answer is right
     * @param fromCard     made from a definition: {@code text} is the definition and the options are terms
     */
    public record Item(QuestionType type, String text, String explanation, int timeLimitSeconds, Integer correctIndex,
                       List<Option> options, boolean fromCard) {
    }

    public record Option(String text, boolean correct) {
    }

    public record Card(String term, String definition) {
    }
}
