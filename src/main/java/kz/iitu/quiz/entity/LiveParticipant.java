package kz.iitu.quiz.entity;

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

    public LiveParticipant(LiveSession session, User student, String nickname, LocalDateTime joinedAt,
                           int firstQuestionIndex) {
        this.session = session;
        this.student = student;
        this.nickname = nickname;
        this.joinedAt = joinedAt;
        this.firstQuestionIndex = firstQuestionIndex;
    }
}
