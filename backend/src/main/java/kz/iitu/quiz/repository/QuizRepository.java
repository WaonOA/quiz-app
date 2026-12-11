package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.Quiz;
import kz.iitu.quiz.entity.QuizStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface QuizRepository extends JpaRepository<Quiz, Long> {

    @Query("""
            select q from Quiz q
            join fetch q.category
            join fetch q.author
            where q.status = :status and q.publicQuiz = true
            order by q.createdAt desc
            """)
    List<Quiz> findCatalog(@Param("status") QuizStatus status);

    @Query("""
            select q from Quiz q
            join fetch q.category c
            join fetch q.author
            where q.status = :status and q.publicQuiz = true and c.id = :categoryId
            order by q.createdAt desc
            """)
    List<Quiz> findCatalogByCategory(@Param("status") QuizStatus status, @Param("categoryId") Long categoryId);

    @EntityGraph(attributePaths = {"category", "author"})
    List<Quiz> findByAuthorIdOrderByUpdatedAtDesc(Long authorId);

    @EntityGraph(attributePaths = {"category", "author"})
    @Query("select q from Quiz q where q.id = :id")
    Optional<Quiz> findWithDetailsById(@Param("id") Long id);

    Optional<Quiz> findByJoinCode(String joinCode);

    boolean existsByJoinCode(String joinCode);

    boolean existsByTitle(String title);
}
