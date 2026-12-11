package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "categories")
@Getter
@Setter
@NoArgsConstructor
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String name;

    /**
     * Stable code of a built-in category ("math", "history", ...): its name is translated with the key
     * {@code category.<code>}. Categories without a code are shown by their name as is.
     */
    @Column(unique = true, length = 40)
    private String code;

    public Category(String name) {
        this.name = name;
    }

    public Category(String code, String name) {
        this.code = code;
        this.name = name;
    }
}
