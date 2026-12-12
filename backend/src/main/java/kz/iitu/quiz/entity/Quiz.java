package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
// PostgreSQL does not index foreign keys automatically: author dashboard and catalog filter use these.
@Table(name = "quizzes", indexes = {
        @Index(name = "idx_quiz_author", columnList = "author_id"),
        @Index(name = "idx_quiz_category", columnList = "category_id")
})
@Getter
@Setter
@NoArgsConstructor
public class Quiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(length = 1000)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuizStatus status = QuizStatus.DRAFT;

    @Column(name = "is_public", nullable = false)
    private boolean publicQuiz = true;

    /** Each attempt gets its own order of questions and answers (Live games keep the authored order). */
    @Column(name = "shuffle_questions", nullable = false, columnDefinition = "boolean default false")
    private boolean shuffleQuestions;

    /** Students may study the questions with their answers as flashcards. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean flashcards;

    /** How many attempts one student may start; null means no limit. Live games do not count. */
    @Column(name = "max_attempts")
    private Integer maxAttempts;

    @Column(nullable = false, unique = true, length = 6)
    private String joinCode;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "quiz", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<Question> questions = new ArrayList<>();

    public void addQuestion(Question question) {
        question.setQuiz(this);
        questions.add(question);
    }

    public boolean isPublished() {
        return status == QuizStatus.PUBLISHED;
    }

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
