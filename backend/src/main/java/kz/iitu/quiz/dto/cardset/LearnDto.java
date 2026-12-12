package kz.iitu.quiz.dto.cardset;

import java.util.List;

/** @param question the next question, null when every card is learned */
public record LearnDto(String title, int total, int recognized, int learned, LearnQuestion question) {

    /** @param options terms to choose from; empty = the term is typed */
    public record LearnQuestion(Long cardId, String definition, List<String> options) {
    }

    /** @param term the right answer */
    public record Result(boolean correct, String term, boolean learned) {
    }
}
