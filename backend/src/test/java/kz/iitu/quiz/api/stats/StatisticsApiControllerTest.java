package kz.iitu.quiz.api.stats;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.http.MediaType;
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

    /** Publishes a one-question quiz of a fresh teacher and lets a fresh student finish it: [teacher, quizId, attemptId]. */
    private Object[] finishedAttempt() throws Exception {
        return finishedAttempt(0);
    }

    /** The same, but the student leaves the page {@code leaves} times before answering: [teacher, quizId, attemptId, student]. */
    private Object[] finishedAttempt(int leaves) throws Exception {
        String teacher = ApiTestSupport.registerBearer(mvc, "TEACHER");
        int category = JsonPath.read(mvc.perform(get("/api/v1/categories").header("Authorization", teacher))
                .andReturn().getResponse().getContentAsString(), "$[0].id");
        String quiz = "{\"title\":\"Report quiz\",\"description\":\"d\",\"categoryId\":" + category + ",\"publicQuiz\":true,\"questions\":["
                + "{\"type\":\"SINGLE_CHOICE\",\"text\":\"Pick A\",\"timeLimitSeconds\":30,\"correctIndex\":0,"
                + "\"options\":[{\"text\":\"A\"},{\"text\":\"B\"}]}]}";
        int quizId = JsonPath.read(mvc.perform(multipart("/api/v1/quizzes").file(new MockMultipartFile("quiz", "",
                        MediaType.APPLICATION_JSON_VALUE, quiz.getBytes())).param("publish", "true")
                        .header("Authorization", teacher))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.id");
        String student = ApiTestSupport.registerBearer(mvc, "STUDENT");
        String take = mvc.perform(get("/api/v1/quizzes/" + quizId + "/take").header("Authorization", student))
                .andReturn().getResponse().getContentAsString();
        int attemptId = JsonPath.read(take, "$.question.attemptId");
        int questionId = JsonPath.read(take, "$.question.questionId");
        int wrong = JsonPath.read(take, "$.question.options[1].id");
        for (int i = 1; i <= leaves; i++) {
            mvc.perform(post("/api/v1/attempts/" + attemptId + "/left").header("Authorization", student))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.leftPageCount").value(i));
        }
        mvc.perform(post("/api/v1/quizzes/" + quizId + "/take").header("Authorization", student)
                .contentType(MediaType.APPLICATION_JSON).content("{\"attemptId\":" + attemptId + ",\"questionId\":"
                        + questionId + ",\"optionIds\":[" + wrong + "]}")).andExpect(status().isOk());
        return new Object[]{teacher, quizId, attemptId, student};
    }

    @Test
    void teacherSeesEveryAttemptAndItsAnswers() throws Exception {
        Object[] a = finishedAttempt();
        mvc.perform(get("/api/v1/statistics/quizzes/" + a[1] + "/attempts").header("Authorization", (String) a[0]))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].attemptId").value(a[2]))
                .andExpect(jsonPath("$[0].studentName").value("Test User"))
                .andExpect(jsonPath("$[0].completed").value(true))
                .andExpect(jsonPath("$[0].scorePercent").value(0));
        mvc.perform(get("/api/v1/statistics/attempts/" + a[2]).header("Authorization", (String) a[0]))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentName").value("Test User"))
                .andExpect(jsonPath("$.result.quizTitle").value("Report quiz"))
                .andExpect(jsonPath("$.result.items[0].selectedAnswers[0].text").value("B"))
                .andExpect(jsonPath("$.result.items[0].correctAnswers[0].text").value("A"));
    }

    @Test
    void anotherTeacherCannotReadTheReport() throws Exception {
        Object[] a = finishedAttempt();
        String other = ApiTestSupport.registerBearer(mvc, "TEACHER");
        for (String path : List.of("/api/v1/statistics/quizzes/" + a[1] + "/attempts", "/api/v1/statistics/attempts/" + a[2])) {
            mvc.perform(get(path).header("Authorization", other))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("error.stats.notAuthor"));
        }
    }

    @Test
    void theTeacherSeesHowOftenTheStudentLeftThePage() throws Exception {
        Object[] a = finishedAttempt(2);
        String teacher = (String) a[0];
        // After the end leaving the page means nothing.
        mvc.perform(post("/api/v1/attempts/" + a[2] + "/left").header("Authorization", (String) a[3]))
                .andExpect(status().isOk()).andExpect(jsonPath("$.leftPageCount").value(2));
        mvc.perform(get("/api/v1/statistics/attempts/" + a[2]).header("Authorization", teacher))
                .andExpect(jsonPath("$.leftPageCount").value(2));
        mvc.perform(get("/api/v1/statistics").param("quizId", String.valueOf(a[1])).header("Authorization", teacher))
                .andExpect(jsonPath("$.leaderboard[0].leftPageCount").value(2));
        mvc.perform(get("/api/v1/statistics/quizzes/" + a[1] + "/attempts").header("Authorization", teacher))
                .andExpect(jsonPath("$[0].leftPageCount").value(2));
        mvc.perform(get("/api/v1/statistics/attempts/" + finishedAttempt()[2]).header("Authorization", teacher))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyTheStudentOfTheAttemptCanMarkIt() throws Exception {
        Object[] a = finishedAttempt();
        mvc.perform(post("/api/v1/attempts/" + a[2] + "/left")
                        .header("Authorization", ApiTestSupport.registerBearer(mvc, "STUDENT")))
                .andExpect(status().is4xxClientError());
        mvc.perform(post("/api/v1/attempts/" + a[2] + "/left").header("Authorization", (String) a[0]))
                .andExpect(status().isForbidden());
    }
}
