package kz.iitu.quiz.entity;

/** State of a Live session. Shown via the message key {@code enum.liveStatus.<NAME>}. */
public enum LiveStatus {

    LOBBY, QUESTION, REVEAL, FINISHED;

    public String getMessageKey() {
        return "enum.liveStatus." + name();
    }
}
