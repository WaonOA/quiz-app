package kz.iitu.quiz.entity;

/** Question type. Shown via the message key {@code enum.questionType.<NAME>}. */
public enum QuestionType {

    SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE,
    /** The student types the answer; the options are the accepted spellings. */
    FILL_BLANK,
    /** Free text, read by the teacher and not graded. */
    OPEN,
    /** The options are stored in the right order and shown mixed. */
    ORDERING,
    /** Every option has a counterpart ({@code matchText}) to be paired with. */
    MATCHING,
    /** One choice without a right answer, not graded. */
    POLL,
    /** Not a question: a lesson slide with a title, a picture and a text (kept in {@code explanation}). */
    SLIDE;

    /** Open answers, polls and slides have no right answer and do not count in the score. */
    public boolean isGraded() {
        return this != OPEN && this != POLL && this != SLIDE;
    }

    /** Answered by picking options; the other types are answered with texts. */
    public boolean isChoice() {
        return this == SINGLE_CHOICE || this == MULTIPLE_CHOICE || this == TRUE_FALSE || this == POLL;
    }

    public String getMessageKey() {
        return "enum.questionType." + name();
    }
}
