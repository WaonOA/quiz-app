package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** A question the student once got wrong and now repeats at growing intervals until it is learned. */
@Entity
@Table(name = "review_items", uniqueConstraints =
        @UniqueConstraint(name = "uk_review_student_question", columnNames = {"student_id", "question_id"}))
@Getter
@NoArgsConstructor
public class ReviewItem {

    /** Days until the next repetition after the 1st, 2nd… correct answer in a row; one more and it is learned. */
    static final int[] INTERVALS = {1, 3, 7, 14};

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    /** Correct answers in a row. */
    @Column(nullable = false)
    private int step;

    /** How many times it was repeated; changes the order of the answers every time. */
    @Column(nullable = false)
    private int repetitions;

    @Column(nullable = false)
    private LocalDateTime dueAt;

    @Column(nullable = false)
    private boolean learned;

    /** A mistake made after this moment starts the question over. */
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public ReviewItem(User student, Question question, LocalDateTime now) {
        this.student = student;
        this.question = question;
        restart(now);
    }

    /** The question is asked again in the same session, after the others. */
    public void restart(LocalDateTime now) {
        step = 0;
        learned = false;
        dueAt = now;
        updatedAt = now;
    }

    public void answered(boolean correct, LocalDateTime now) {
        repetitions++;
        if (!correct) {
            restart(now);
            return;
        }
        if (step == INTERVALS.length) {
            learned = true;
        } else {
            dueAt = now.toLocalDate().plusDays(INTERVALS[step]).atStartOfDay();
            step++;
        }
        updatedAt = now;
    }

    public boolean isDue(LocalDateTime now) {
        return !learned && !dueAt.isAfter(now);
    }
}
