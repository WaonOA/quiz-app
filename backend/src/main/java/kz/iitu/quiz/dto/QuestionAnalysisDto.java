package kz.iitu.quiz.dto;

import kz.iitu.quiz.entity.QuestionType;

import java.util.List;

/**
 * How the students answered one question.
 *
 * @param skipped how many gave no answer (the time ran out)
 * @param options how often every option was picked; empty for types answered with texts
 * @param topWrong the most common wrong answer, null when nobody gave one
 */
public record QuestionAnalysisDto(Long questionId, QuestionType type, String text, long answers, int correctPercent,
                                  long skipped, Difficulty difficulty, List<Option> options, WrongAnswer topWrong) {

    public enum Difficulty {
        /** Too few answers to judge. */
        UNKNOWN, EASY, NORMAL, HARD
    }

    public record Option(Long id, String letter, String text, boolean correct, long count) {
    }

    /** Either an option or the lines of a text answer. */
    public record WrongAnswer(OptionView option, List<String> texts, long count) {
    }
}
