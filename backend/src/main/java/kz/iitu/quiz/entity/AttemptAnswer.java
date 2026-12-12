package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "attempt_answers", uniqueConstraints =
        @UniqueConstraint(name = "uk_attempt_question", columnNames = {"attempt_id", "question_id"}),
        indexes = @Index(name = "idx_attempt_answer_question", columnList = "question_id"))
@Getter
@Setter
@NoArgsConstructor
public class AttemptAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attempt_id", nullable = false)
    private Attempt attempt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    /** Chosen options; empty when the time ran out. */
    @ManyToMany
    @JoinTable(name = "attempt_answer_options",
            joinColumns = @JoinColumn(name = "attempt_answer_id"),
            inverseJoinColumns = @JoinColumn(name = "answer_option_id"))
    private Set<AnswerOption> selectedOptions = new HashSet<>();

    /**
     * Single-answer column from before multiple choice existed. DataInitializer copies its values into
     * {@link #selectedOptions} and clears it; it is not used anywhere else.
     */
    @Deprecated
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "selected_option_id")
    private AnswerOption selectedOption;

    /** Answer given as text: typed, or the chosen order / pairs with one item per line. */
    @Column(length = 4000)
    private String textAnswer;

    @Column(nullable = false)
    private boolean correct;

    public AttemptAnswer(Question question, Set<AnswerOption> selectedOptions, String textAnswer, boolean correct) {
        this.question = question;
        this.selectedOptions = new HashSet<>(selectedOptions);
        this.textAnswer = textAnswer;
        this.correct = correct;
    }
}
