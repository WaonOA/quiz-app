package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, unique = true, length = 160)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Interface language chosen by the user ("ru", "kk", "en"); applied at login. Null until first chosen. */
    @Column(length = 5)
    private String preferredLanguage;

    /** Joined a Live game by PIN without registration: has no real email and no known password. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean guest;

    /** One of {@link Avatars#ALL}, or null: initials are shown. */
    @Column(length = 16)
    private String avatar;

    /** An uploaded picture ({@code /uploads/...}); shown instead of {@link #avatar} when set. */
    @Column(length = 120)
    private String avatarImage;

    /** A short line under the name, e.g. "Преподаю Java". */
    @Column(length = 80)
    private String status;

    @Column(length = 300)
    private String bio;

    /** One of {@link ProfileCovers#ALL}; null = the default cover. */
    @Column(length = 16)
    private String cover;

    public User(String fullName, String email, String passwordHash, Role role) {
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
