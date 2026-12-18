package kz.iitu.quiz.entity;

import java.time.Instant;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "live_participants", uniqueConstraints =
        @UniqueConstraint(name = "uk_live_participant", columnNames = {"session_id", "student_id"}))
@Getter
@Setter
@NoArgsConstructor
public class LiveParticipant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private LiveSession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(nullable = false, length = 120)
    private String nickname;

    @Column(nullable = false)
    private int score;

    @Column(nullable = false)
    private LocalDateTime joinedAt;

    /** Index of the first question this participant plays (students joining mid-game start with the next one). */
    @Column(nullable = false)
    private int firstQuestionIndex;

    /** Place after the latest reveal (0 = not ranked yet). */
    @Column(nullable = false)
    private int currentRank;

    /** Place after the reveal before that, used to show how places changed. */
    @Column(nullable = false)
    private int previousRank;

    /** Self-paced game: the question this participant is on (-1 = not started, number of questions = done). */
    @Column(nullable = false, columnDefinition = "integer default -1")
    private int currentIndex = -1;

    private Instant questionStartedAt;

    /** Self-paced game: the current question is answered or its time is over, its solution has been shown. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean questionClosed;

    /** Correct answers in a row. */
    @Column(nullable = false, columnDefinition = "integer default 0")
    private int streak;

    /** How many times the player left the game page (another tab or app) during the game. */
    @Column(name = "left_page_count", nullable = false, columnDefinition = "integer default 0")
    private int leftPageCount;

    /** Index of the question each booster was used on; null = still available. */
    private Integer doubleIndex;
    private Integer fiftyIndex;

    public LiveParticipant(LiveSession session, User student, String nickname, LocalDateTime joinedAt,
                           int firstQuestionIndex) {
        this.session = session;
        this.student = student;
        this.nickname = nickname;
        this.joinedAt = joinedAt;
        this.firstQuestionIndex = firstQuestionIndex;
    }
}
