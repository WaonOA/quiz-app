package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.CardSet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CardSetRepository extends JpaRepository<CardSet, Long> {

    /** The user's own sets and the shared ones the user has started to learn. */
    @Query("""
            select s from CardSet s
            join fetch s.owner
            where s.owner.id = :userId
               or (s.shared = true
                   and exists (select p.id from CardProgress p where p.card.cardSet = s and p.user.id = :userId))
            order by s.updatedAt desc, s.id desc
            """)
    List<CardSet> findForUser(@Param("userId") Long userId);

    /** Rows: [setId, number of cards]. */
    @Query("select c.cardSet.id, count(c) from Card c where c.cardSet in :sets group by c.cardSet.id")
    List<Object[]> cardCounts(@Param("sets") List<CardSet> sets);
}
