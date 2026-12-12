package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.CardProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CardProgressRepository extends JpaRepository<CardProgress, Long> {

    @Query("select p from CardProgress p where p.user.id = :userId and p.card.cardSet.id = :setId")
    List<CardProgress> findByUserAndSet(@Param("userId") Long userId, @Param("setId") Long setId);

    /** Rows: [setId, number of cards the user has learned]. */
    @Query("""
            select c.cardSet.id, count(p) from CardProgress p join p.card c
            where p.user.id = :userId and p.level = :learned
            group by c.cardSet.id
            """)
    List<Object[]> learnedCounts(@Param("userId") Long userId, @Param("learned") int learned);

    @Modifying
    @Query("""
            delete from CardProgress p
            where p.user.id = :userId and p.card.id in (select c.id from Card c where c.cardSet.id = :setId)
            """)
    void deleteByUserAndSet(@Param("userId") Long userId, @Param("setId") Long setId);
}
