package kz.iitu.quiz.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "cards", indexes = @Index(name = "idx_card_set", columnList = "card_set_id"))
@Getter
@Setter
@NoArgsConstructor
public class Card {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "card_set_id", nullable = false)
    private CardSet cardSet;

    @Column(nullable = false, length = 200)
    private String term;

    @Column(nullable = false, length = 500)
    private String definition;

    @Column(nullable = false)
    private int orderIndex;

    public Card(CardSet cardSet) {
        this.cardSet = cardSet;
    }
}
