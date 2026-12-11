package kz.iitu.quiz.entity;

/** Quiz lifecycle status. Shown via the message key {@code enum.quizStatus.<NAME>}. */
public enum QuizStatus {

    DRAFT, PUBLISHED;

    public String getMessageKey() {
        return "enum.quizStatus." + name();
    }
}
