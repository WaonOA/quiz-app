package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "answer_options", indexes = @Index(name = "idx_option_question", columnList = "question_id"))
@Getter
@Setter
@NoArgsConstructor
public class AnswerOption {

    public static final String LETTERS = "ABCDEF";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @Column(nullable = false, length = 500)
    private String text;

    /** The right-hand side of the pair, for MATCHING questions only. */
    @Column(length = 500)
    private String matchText;

    @Column(nullable = false)
    private boolean correct;

    /** 0..5, displayed as A..F. */
    @Column(nullable = false)
    private int orderIndex;

    public AnswerOption(String text, boolean correct, int orderIndex) {
        this.text = text;
        this.correct = correct;
        this.orderIndex = orderIndex;
    }

    public String getLetter() {
        return String.valueOf(LETTERS.charAt(orderIndex));
    }
}
