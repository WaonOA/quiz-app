package kz.iitu.quiz.dto;

import java.time.LocalDateTime;

public enum StatsPeriod {
    WEEK(7),
    MONTH(30),
    ALL(-1);

    private static final LocalDateTime BEGINNING = LocalDateTime.of(1970, 1, 1, 0, 0);

    private final int days;

    StatsPeriod(int days) {
        this.days = days;
    }

    public String getMessageKey() {
        return "enum.period." + name();
    }

    public LocalDateTime from(LocalDateTime now) {
        return days < 0 ? BEGINNING : now.minusDays(days);
    }
}
