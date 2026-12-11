package kz.iitu.quiz.entity;

/** Question type. Shown via the message key {@code enum.questionType.<NAME>}. */
public enum QuestionType {

    SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE;

    public String getMessageKey() {
        return "enum.questionType." + name();
    }
}
