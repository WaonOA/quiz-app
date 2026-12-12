package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

/** How well a user knows a card: first it is recognized among options, then typed from memory. */
@Entity
@Table(name = "card_progress", uniqueConstraints =
        @UniqueConstraint(name = "uk_card_progress_user_card", columnNames = {"user_id", "card_id"}))
@Getter
@NoArgsConstructor
public class CardProgress {

    public static final int RECOGNIZED = 1;
    public static final int LEARNED = 2;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** A card deleted from its set takes everyone's progress with it. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "card_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Card card;

    @Column(nullable = false)
    private int level;

    /** How many times it was answered; changes the order of the options every time. */
    @Column(nullable = false)
    private int answers;

    @Column(nullable = false)
    private LocalDateTime answeredAt;

    public CardProgress(User user, Card card) {
        this.user = user;
        this.card = card;
    }

    public void answered(boolean correct, LocalDateTime now) {
        level = correct ? Math.min(level + 1, LEARNED) : 0;
        answers++;
        answeredAt = now;
    }

    public boolean isLearned() {
        return level == LEARNED;
    }
}
