package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDateTime;

@Entity
@Table(name = "live_sessions", indexes = @Index(name = "idx_live_pin", columnList = "pin"))
@Getter
@Setter
@NoArgsConstructor
public class LiveSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "host_id", nullable = false)
    private User host;

    /** 6-digit PIN, unique among sessions that are not FINISHED (checked in LiveSessionService). */
    @Column(nullable = false, length = 6)
    private String pin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LiveStatus status = LiveStatus.LOBBY;

    /** -1 while in the lobby. */
    @Column(nullable = false)
    private int currentQuestionIndex = -1;

    private Instant questionStartedAt;

    /** Everyone goes through the questions at their own pace; the position is kept in LiveParticipant. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean selfPaced;

    /** Points for answer streaks and one-time boosters, chosen by the host at the start. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean bonuses;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime finishedAt;

    public LiveSession(Quiz quiz, User host, String pin, LocalDateTime createdAt) {
        this.quiz = quiz;
        this.host = host;
        this.pin = pin;
        this.createdAt = createdAt;
    }

    public boolean isActive() {
        return status != LiveStatus.FINISHED;
    }
}
