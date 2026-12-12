package kz.iitu.quiz.api.review;

import com.jayway.jsonpath.JsonPath;
import kz.iitu.quiz.support.ApiTestSupport;
import kz.iitu.quiz.support.MutableClock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReviewApiTest {

    private static final MutableClock CLOCK = new MutableClock(Instant.parse("2026-12-01T10:00:00Z"));

    @Autowired MockMvc mvc;
    @TestBean Clock clock;

    static Clock clock() {
        return CLOCK;
    }

    private final String email = "r" + UUID.randomUUID() + "@quiz.kz";

    /** A fresh token every time: the clock moves by days. */
    private String student() throws Exception {
        return ApiTestSupport.bearer(mvc, email);
    }

    private ResultActions send(String path, String json) throws Exception {
        return mvc.perform(post(path).header("Authorization", student()).contentType(MediaType.APPLICATION_JSON)
                .content(json.replace('\'', '"')));
    }

    private ResultActions review() throws Exception {
        return mvc.perform(get("/api/v1/review").header("Authorization", student())).andExpect(status().isOk());
    }

    private String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    /** Takes the quiz "6 x 7, cat": the first question with the given option text, the second always right. */
    private void takeQuiz(int quizId, String pick) throws Exception {
        for (String text : new String[]{pick, "cat"}) {
            String take = body(mvc.perform(get("/api/v1/quizzes/" + quizId + "/take").header("Authorization", student())));
            send("/api/v1/quizzes/" + quizId + "/take", "{'attemptId':" + JsonPath.read(take, "$.question.attemptId")
                    + ",'questionId':" + JsonPath.read(take, "$.question.questionId") + ",'optionIds':["
                    + option(take, "$.question", text) + "]}").andExpect(status().isOk());
        }
    }

    private static int option(String json, String at, String text) {
        return JsonPath.<java.util.List<Integer>>read(json, at + ".options[?(@.text == '" + text + "')].id").get(0);
    }

    private ResultActions answer(String text) throws Exception {
        String next = body(review());
        return send("/api/v1/review", "{'questionId':" + JsonPath.read(next, "$.question.questionId")
                + ",'optionIds':[" + option(next, "$.question", text) + "]}").andExpect(status().isOk());
    }

    @Test
    void aMistakeComesBackAtGrowingIntervalsUntilItIsLearned() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(
                ("{'fullName':'Rev','email':'" + email + "','password':'password123','role':'STUDENT'}")
                        .replace('\'', '"'))).andExpect(status().isCreated());
        String teacher = ApiTestSupport.registerBearer(mvc, "TEACHER");
        int category = JsonPath.read(body(mvc.perform(get("/api/v1/categories").header("Authorization", teacher))), "$[0].id");
        String quiz = ("{'title':'Mix','description':'d','categoryId':" + category + ",'publicQuiz':true,'questions':["
                + "{'type':'SINGLE_CHOICE','text':'6 x 7','explanation':'Six sevens','timeLimitSeconds':30,'correctIndex':0,"
                + "'options':[{'text':'42'},{'text':'48'}]},"
                + "{'type':'SINGLE_CHOICE','text':'Meow?','timeLimitSeconds':30,'correctIndex':0,"
                + "'options':[{'text':'cat'},{'text':'dog'}]}]}").replace('\'', '"');
        int quizId = JsonPath.read(body(mvc.perform(multipart("/api/v1/quizzes").file(new MockMultipartFile("quiz", "",
                MediaType.APPLICATION_JSON_VALUE, quiz.getBytes())).param("publish", "true")
                .header("Authorization", teacher)).andExpect(status().isOk())), "$.id");
        mvc.perform(get("/api/v1/review").header("Authorization", teacher)).andExpect(status().isForbidden());

        review().andExpect(jsonPath("$.learning").value(0)).andExpect(jsonPath("$.question").isEmpty());
        takeQuiz(quizId, "48");

        // Only the mistake is asked, without its answer.
        String first = body(review().andExpect(jsonPath("$.due").value(1))
                .andExpect(jsonPath("$.question.text").value("6 x 7"))
                .andExpect(jsonPath("$.question.quizTitle").value("Mix")));
        assertThat(first).doesNotContain("correct").doesNotContain("Six sevens");

        answer("48").andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.correctOptionIds[0]").value(option(first, "$.question", "42")))
                .andExpect(jsonPath("$.explanation").value("Six sevens"));
        review().andExpect(jsonPath("$.due").value(1)); // asked again at once

        answer("42").andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.nextDue").value("2026-12-02T00:00:00"));
        review().andExpect(jsonPath("$.due").value(0)).andExpect(jsonPath("$.learning").value(1))
                .andExpect(jsonPath("$.nextDue").value("2026-12-02T00:00:00"));
        send("/api/v1/review", "{'questionId':" + JsonPath.read(first, "$.question.questionId") + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("error.review.notDue"));

        CLOCK.advance(Duration.ofDays(1));
        answer("42").andExpect(jsonPath("$.nextDue").value("2026-12-05T00:00:00"));

        // The same mistake in a new attempt starts it over.
        CLOCK.advance(Duration.ofHours(1));
        takeQuiz(quizId, "48");
        CLOCK.advance(Duration.ofMinutes(1));
        for (int days : new int[]{1, 3, 7, 14}) {
            answer("42").andExpect(jsonPath("$.learned").value(false));
            review().andExpect(jsonPath("$.due").value(0));
            CLOCK.advance(Duration.ofDays(days));
        }
        answer("42").andExpect(jsonPath("$.learned").value(true)).andExpect(jsonPath("$.nextDue").isEmpty());
        review().andExpect(jsonPath("$.learned").value(1)).andExpect(jsonPath("$.learning").value(0));
    }
}
