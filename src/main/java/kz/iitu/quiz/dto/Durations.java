package kz.iitu.quiz.dto;

public final class Durations {

    private Durations() {
    }

    /** 75 -> "1:15", 3725 -> "1:02:05". */
    public static String clock(long seconds) {
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }
}
