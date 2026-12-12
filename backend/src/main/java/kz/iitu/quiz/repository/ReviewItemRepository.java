package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.ReviewItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReviewItemRepository extends JpaRepository<ReviewItem, Long> {

    /** In the order they are asked. */
    @Query("""
            select r from ReviewItem r
            join fetch r.question q
            join fetch q.quiz
            where r.student.id = :studentId
            order by r.dueAt, r.id
            """)
    List<ReviewItem> findByStudent(@Param("studentId") Long studentId);
}
