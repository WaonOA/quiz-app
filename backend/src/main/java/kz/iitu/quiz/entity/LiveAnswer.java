package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "live_answers", uniqueConstraints =
        @UniqueConstraint(name = "uk_live_answer", columnNames = {"participant_id", "question_id"}))
@Getter
@Setter
@NoArgsConstructor
public class LiveAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "participant_id", nullable = false)
    private LiveParticipant participant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @ManyToMany
    @JoinTable(name = "live_answer_options",
            joinColumns = @JoinColumn(name = "live_answer_id"),
            inverseJoinColumns = @JoinColumn(name = "answer_option_id"))
    private Set<AnswerOption> selectedOptions = new HashSet<>();

    /** Answer given as text: typed, or the chosen order / pairs with one item per line. */
    @Column(length = 4000)
    private String textAnswer;

    @Column(nullable = false)
    private boolean correct;

    @Column(nullable = false)
    private long responseTimeMs;

    @Column(nullable = false)
    private int pointsAwarded;

    public LiveAnswer(LiveParticipant participant, Question question, Set<AnswerOption> selectedOptions,
                      String textAnswer, boolean correct, long responseTimeMs, int pointsAwarded) {
        this.participant = participant;
        this.question = question;
        this.selectedOptions = new HashSet<>(selectedOptions);
        this.textAnswer = textAnswer;
        this.correct = correct;
        this.responseTimeMs = responseTimeMs;
        this.pointsAwarded = pointsAwarded;
    }
}
