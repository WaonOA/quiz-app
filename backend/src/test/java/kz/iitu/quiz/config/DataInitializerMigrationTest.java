package kz.iitu.quiz.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThatCode;

@SpringBootTest
@ActiveProfiles("test")
class DataInitializerMigrationTest {

    @Autowired DataInitializer initializer;
    @Autowired JdbcTemplate jdbc;

    /** Databases created when only three question types existed refuse the new ones until the check is dropped. */
    @Test
    void theOldQuestionTypeCheckIsDropped() {
        jdbc.execute("alter table questions drop constraint if exists questions_type_check");
        jdbc.execute("alter table questions add constraint questions_type_check "
                + "check (type in ('SINGLE_CHOICE','MULTIPLE_CHOICE','TRUE_FALSE'))");
        initializer.migrate();
        Long quizId = jdbc.queryForObject("select min(id) from quizzes", Long.class);
        assertThatCode(() -> {
            jdbc.update("insert into questions (quiz_id, type, text, time_limit_seconds, order_index) "
                    + "values (?, 'POLL', 'migration check', 30, 99)", quizId);
            jdbc.update("delete from questions where text = 'migration check'");
        }).doesNotThrowAnyException();
    }
}
