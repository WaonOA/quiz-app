package kz.iitu.quiz.api.attempt;

import com.jayway.jsonpath.JsonPath;
import kz.iitu.quiz.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AttemptApiControllerTest {

    @Autowired MockMvc mvc;

    int demoQuizId(String token) throws Exception {
        String body = mvc.perform(get("/api/v1/quizzes").param("q", "Algebra basics").header("Authorization", token))
                .andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(body, "$.items[?(@.title == 'Algebra basics')].id");
        return ids.get(0);
    }

    String take(String token, int quizId) throws Exception {
        return mvc.perform(get("/api/v1/quizzes/" + quizId + "/take").header("Authorization", token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Answers every question with its first option; returns the finished attempt id. */
    int playThrough(String token, int quizId) throws Exception {
        for (int guard = 0; guard < 50; guard++) {
            String state = take(token, quizId);
            Integer finished = JsonPath.read(state, "$.finishedAttemptId");
            if (finished != null) {
                return finished;
            }
            int attemptId = JsonPath.read(state, "$.question.attemptId");
            int questionId = JsonPath.read(state, "$.question.questionId");
            int optionId = JsonPath.read(state, "$.question.options[0].id");
            String submitted = mvc.perform(post("/api/v1/quizzes/" + quizId + "/take").header("Authorization", token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"attemptId\":" + attemptId + ",\"questionId\":" + questionId
                                    + ",\"optionIds\":[" + optionId + "]}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.attemptId").value(attemptId))
                    .andReturn().getResponse().getContentAsString();
            if (JsonPath.<Boolean>read(submitted, "$.finished")) {
                return attemptId;
            }
        }
        throw new AssertionError("quiz never finished");
    }

    @Test
    void takeNeverExposesCorrectFlag() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "STUDENT");
        String state = take(token, demoQuizId(token));

        assertThat((Integer) JsonPath.read(state, "$.question.number")).isEqualTo(1);
        assertThat((List<?>) JsonPath.read(state, "$.question.options")).isNotEmpty();
        assertThat(state).doesNotContainIgnoringCase("correct");
    }

    @Test
    void fullAttemptFlowShowsResultAndHistory() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "STUDENT");
        int quizId = demoQuizId(token);
        int attemptId = playThrough(token, quizId);

        mvc.perform(get("/api/v1/attempts/" + attemptId).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quizId").value(quizId))
                .andExpect(jsonPath("$.scorePercent").isNumber())
                .andExpect(jsonPath("$.timeSpentSeconds").isNumber())
                .andExpect(jsonPath("$.items[0].correctAnswers").isArray());
        mvc.perform(get("/api/v1/attempts").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAttempts").value(1))
                .andExpect(jsonPath("$.rows[0].attemptId").value(attemptId))
                .andExpect(jsonPath("$.rows[0].finishedAt").isString());
        mvc.perform(get("/api/v1/attempts").param("q", "no-such-quiz").param("period", "WEEK")
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(0));
    }

    @Test
    void exitEndsTheAttempt() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "STUDENT");
        int attemptId = JsonPath.read(take(token, demoQuizId(token)), "$.question.attemptId");

        mvc.perform(post("/api/v1/attempts/" + attemptId + "/exit").header("Authorization", token))
                .andExpect(status().isNoContent());
    }

    @Test
    void foreignAttemptForbidden() throws Exception {
        String owner = ApiTestSupport.registerBearer(mvc, "STUDENT");
        int attemptId = playThrough(owner, demoQuizId(owner));
        String other = ApiTestSupport.registerBearer(mvc, "STUDENT");

        mvc.perform(get("/api/v1/attempts/" + attemptId).header("Authorization", other))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("error.attempt.notYours"));
    }

    @Test
    void teacherCannotTakeOrListAttempts() throws Exception {
        String teacher = ApiTestSupport.bearer(mvc, "teacher@quiz.kz");
        int quizId = demoQuizId(teacher);

        mvc.perform(get("/api/v1/quizzes/" + quizId + "/take").header("Authorization", teacher))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/attempts").header("Authorization", teacher))
                .andExpect(status().isForbidden());
    }
}
