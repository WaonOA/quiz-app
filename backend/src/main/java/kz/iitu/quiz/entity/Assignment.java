package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** A quiz given to a class for a period. Attempts made within the period count as its results. */
@Entity
@Table(name = "assignments", indexes = {
        @Index(name = "idx_assignment_classroom", columnList = "classroom_id"),
        @Index(name = "idx_assignment_quiz", columnList = "quiz_id")
})
@Getter
@Setter
@NoArgsConstructor
public class Assignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @Column(nullable = false)
    private LocalDateTime opensAt;

    @Column(nullable = false)
    private LocalDateTime dueAt;

    public Assignment(Classroom classroom, Quiz quiz, LocalDateTime opensAt, LocalDateTime dueAt) {
        this.classroom = classroom;
        this.quiz = quiz;
        this.opensAt = opensAt;
        this.dueAt = dueAt;
    }

    /** True if the attempt was both started and finished within the period. */
    public boolean accepts(Attempt attempt) {
        return !attempt.getStartedAt().isBefore(opensAt)
                && attempt.getFinishedAt() != null && !attempt.getFinishedAt().isAfter(dueAt);
    }
}
