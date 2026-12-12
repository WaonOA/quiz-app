package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/** A teacher's group of students. Students join it with the code. */
@Entity
@Table(name = "classrooms", indexes = @Index(name = "idx_classroom_teacher", columnList = "teacher_id"))
@Getter
@Setter
@NoArgsConstructor
public class Classroom {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private User teacher;

    @Column(nullable = false, unique = true, length = 6)
    private String joinCode;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @ManyToMany
    @JoinTable(name = "classroom_students",
            joinColumns = @JoinColumn(name = "classroom_id"),
            inverseJoinColumns = @JoinColumn(name = "student_id"))
    private Set<User> students = new HashSet<>();

    public Classroom(String name, User teacher, String joinCode, LocalDateTime createdAt) {
        this.name = name;
        this.teacher = teacher;
        this.joinCode = joinCode;
        this.createdAt = createdAt;
    }
}
