package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.Classroom;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClassroomRepository extends JpaRepository<Classroom, Long> {

    @EntityGraph(attributePaths = {"teacher", "students"})
    List<Classroom> findByTeacherIdOrderByName(Long teacherId);

    @Query("""
            select distinct c from Classroom c
            join fetch c.teacher
            left join fetch c.students
            where exists (select 1 from c.students s where s.id = :studentId)
            order by c.name
            """)
    List<Classroom> findByStudent(@Param("studentId") Long studentId);

    @EntityGraph(attributePaths = {"teacher", "students"})
    @Query("select c from Classroom c where c.id = :id")
    Optional<Classroom> findWithStudentsById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"teacher", "students"})
    Optional<Classroom> findByJoinCode(String joinCode);

    boolean existsByJoinCode(String joinCode);
}
