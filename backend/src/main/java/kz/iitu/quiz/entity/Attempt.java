package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "attempts", indexes = {
        @Index(name = "idx_attempt_quiz", columnList = "quiz_id"),
        @Index(name = "idx_attempt_student", columnList = "student_id")
})
@Getter
@Setter
@NoArgsConstructor
public class Attempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(nullable = false)
    private LocalDateTime startedAt;

    /** Set when the attempt is completed or abandoned (Exit quiz). Null while in progress. */
    private LocalDateTime finishedAt;

    /** When the currently shown question was first displayed — used for server-side timer checks. */
    private LocalDateTime currentQuestionStartedAt;

    private Integer scorePercent;

    @Column(nullable = false)
    private int correctCount;

    @Column(nullable = false)
    private int incorrectCount;

    @Column(nullable = false)
    private long timeSpentSeconds;

    @Column(nullable = false)
    private boolean completed;

    /** How many times the student left the page (another tab or app) while the attempt ran. */
    @Column(name = "left_page_count", nullable = false, columnDefinition = "integer default 0")
    private int leftPageCount;

    /** Created from a Live session result. */
    @Column(name = "is_live", nullable = false, columnDefinition = "boolean default false")
    private boolean live;

    @OneToMany(mappedBy = "attempt", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AttemptAnswer> answers = new ArrayList<>();

    public Attempt(Quiz quiz, User student, LocalDateTime startedAt) {
        this.quiz = quiz;
        this.student = student;
        this.startedAt = startedAt;
        this.currentQuestionStartedAt = startedAt;
    }

    public boolean isInProgress() {
        return finishedAt == null;
    }

    public void addAnswer(AttemptAnswer answer) {
        answer.setAttempt(this);
        answers.add(answer);
    }
}
