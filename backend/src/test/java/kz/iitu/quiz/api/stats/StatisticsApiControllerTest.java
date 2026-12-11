package kz.iitu.quiz.api.stats;

import com.jayway.jsonpath.JsonPath;
import kz.iitu.quiz.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StatisticsApiControllerTest {

    @Autowired MockMvc mvc;

    @Test
    void teacherGetsOwnStats() throws Exception {
        String teacher = ApiTestSupport.bearer(mvc, "teacher@quiz.kz");
        String body = mvc.perform(get("/api/v1/statistics").header("Authorization", teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quizzes").isArray())
                .andReturn().getResponse().getContentAsString();
        List<Integer> quizIds = JsonPath.read(body, "$.quizzes[*].id");

        mvc.perform(get("/api/v1/statistics").param("quizId", String.valueOf(quizIds.get(0))).param("period", "MONTH")
                        .header("Authorization", teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedQuizId").value(quizIds.get(0)))
                .andExpect(jsonPath("$.period").value("MONTH"))
                .andExpect(jsonPath("$.attempts").isNumber())
                .andExpect(jsonPath("$.distribution.length()").value(5))
                .andExpect(jsonPath("$.leaderboard").isArray());
    }

    @Test
    void studentForbidden() throws Exception {
        mvc.perform(get("/api/v1/statistics").header("Authorization", ApiTestSupport.bearer(mvc, "student1@quiz.kz")))
                .andExpect(status().isForbidden());
    }

    @Test
    void foreignQuizForbidden() throws Exception {
        String teacher = ApiTestSupport.bearer(mvc, "teacher@quiz.kz");
        String body = mvc.perform(get("/api/v1/statistics").header("Authorization", teacher))
                .andReturn().getResponse().getContentAsString();
        int quizId = JsonPath.<List<Integer>>read(body, "$.quizzes[*].id").get(0);

        mvc.perform(get("/api/v1/statistics").param("quizId", String.valueOf(quizId))
                        .header("Authorization", ApiTestSupport.registerBearer(mvc, "TEACHER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("error.stats.notAuthor"));
    }
}
