package kz.iitu.quiz.entity;

/** User role. Shown via the message key {@code enum.role.<NAME>}. */
public enum Role {

    TEACHER, STUDENT;

    public String getMessageKey() {
        return "enum.role." + name();
    }
}
