package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "questions", indexes = @Index(name = "idx_question_quiz", columnList = "quiz_id"))
@Getter
@Setter
@NoArgsConstructor
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    /** Existing rows get SINGLE_CHOICE through the column default when ddl-auto adds the column. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20) default 'SINGLE_CHOICE'")
    private QuestionType type = QuestionType.SINGLE_CHOICE;

    @Column(nullable = false, length = 1000)
    private String text;

    /** Uploaded (/uploads/...) or bundled (/images/...) picture shown above the question. */
    @Column(length = 300)
    private String imageUrl;

    /** Why the right answer is right; shown only in the review after the attempt. */
    @Column(length = 1000)
    private String explanation;

    @Column(nullable = false)
    private int timeLimitSeconds;

    @Column(nullable = false)
    private int orderIndex;

    @OneToMany(mappedBy = "question", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<AnswerOption> options = new ArrayList<>();

    public Question(String text, int timeLimitSeconds, int orderIndex) {
        this(QuestionType.SINGLE_CHOICE, text, timeLimitSeconds, orderIndex);
    }

    public Question(QuestionType type, String text, int timeLimitSeconds, int orderIndex) {
        this.type = type;
        this.text = text;
        this.timeLimitSeconds = timeLimitSeconds;
        this.orderIndex = orderIndex;
    }

    public void addOption(AnswerOption option) {
        option.setQuestion(this);
        options.add(option);
    }
}
