package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.Quiz;
import kz.iitu.quiz.entity.QuizStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface QuizRepository extends JpaRepository<Quiz, Long> {

    /**
     * Published public quizzes, newest first. {@code categoryId} null = every subject; {@code search} is a
     * lower-case LIKE pattern on the title and description, or "" for no search.
     */
    @Query(value = """
            select q from Quiz q
            join fetch q.category c
            join fetch q.author
            where q.status = :status and q.publicQuiz = true
              and (:categoryId is null or c.id = :categoryId)
              and (:search = '' or lower(q.title) like :search or lower(coalesce(q.description, '')) like :search)
            order by q.createdAt desc, q.id desc
            """, countQuery = """
            select count(q) from Quiz q
            join q.category c
            where q.status = :status and q.publicQuiz = true
              and (:categoryId is null or c.id = :categoryId)
              and (:search = '' or lower(q.title) like :search or lower(coalesce(q.description, '')) like :search)
            """)
    Page<Quiz> findCatalog(@Param("status") QuizStatus status, @Param("categoryId") Long categoryId,
                           @Param("search") String search, Pageable pageable);

    @EntityGraph(attributePaths = {"category", "author"})
    List<Quiz> findByAuthorIdOrderByUpdatedAtDesc(Long authorId);

    @EntityGraph(attributePaths = {"category", "author"})
    @Query("select q from Quiz q where q.id = :id")
    Optional<Quiz> findWithDetailsById(@Param("id") Long id);

    Optional<Quiz> findByJoinCode(String joinCode);

    boolean existsByJoinCode(String joinCode);

    boolean existsByTitle(String title);
}
