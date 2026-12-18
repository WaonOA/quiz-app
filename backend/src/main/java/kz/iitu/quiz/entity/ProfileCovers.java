package kz.iitu.quiz.entity;

import java.util.Set;

/** Profile cover colours (the same list, with the colours, is in the frontend's covers.js). */
public final class ProfileCovers {

    public static final Set<String> ALL = Set.of("ocean", "sunset", "forest", "grape", "night", "sand");

    public static final int STATUS_MAX = 80;
    public static final int BIO_MAX = 300;

    private ProfileCovers() {
    }
}
