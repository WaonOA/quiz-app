package kz.iitu.quiz.entity;

import java.util.Set;

/** Pictures a user can choose for the profile and Live games (the same list is in the frontend's avatars.js). */
public final class Avatars {

    public static final Set<String> ALL = Set.of(
            "🦊", "🐼", "🐯", "🦁", "🐨", "🐸", "🐵", "🐧", "🦉", "🦄",
            "🐙", "🐢", "🐬", "🦋", "🐝", "🐺", "🐰", "🐱", "🐶", "🐻");

    private Avatars() {
    }
}
