package kz.iitu.quiz.api.quiz;

import java.nio.charset.StandardCharsets;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import kz.iitu.quiz.repository.QuizRepository;
import kz.iitu.quiz.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The question types beyond plain choices, from saving to the result. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class QuestionTypesApiTest {

    @Autowired MockMvc mvc;

    private static String question(String type, String text, String options) {
        return "{'type':'" + type + "','text':'" + text + "','timeLimitSeconds':30,'options':[" + options + "]}";
    }

    private String quiz(String token, String... questions) throws Exception {
        int category = JsonPath.read(mvc.perform(get("/api/v1/categories").header("Authorization", token))
                .andReturn().getResponse().getContentAsString(), "$[0].id");
        return ("{'title':'Types','description':'d','categoryId':" + category + ",'publicQuiz':true,'questions':["
                + String.join(",", questions) + "]}").replace('\'', '"');
    }

    private ResultActions save(String token, String json) throws Exception {
        return mvc.perform(multipart("/api/v1/quizzes").file(QuizApiControllerTest.quizPart(json))
                .param("publish", "true").header("Authorization", token));
    }

    private String take(String student, int quizId) throws Exception {
        return mvc.perform(get("/api/v1/quizzes/" + quizId + "/take").header("Authorization", student))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String answer(String student, int quizId, String take, String fields) throws Exception {
        String json = "{'attemptId':" + JsonPath.read(take, "$.question.attemptId") + ",'questionId':"
                + JsonPath.read(take, "$.question.questionId") + "," + fields + "}";
        return mvc.perform(post("/api/v1/quizzes/" + quizId + "/take").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content(json.replace('\'', '"')))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void everyNewTypeIsTakenAndOnlyGradedOnesCount() throws Exception {
        String teacher = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String body = save(teacher, quiz(teacher,
                question("FILL_BLANK", "Capital of France", "{'text':'Paris'}"),
                question("ORDERING", "Sort", "{'text':'one'},{'text':'two'},{'text':'three'}"),
                question("MATCHING", "Match", "{'text':'cat','matchText':'meow'},{'text':'dog','matchText':'woof'}"),
                question("POLL", "Vote", "{'text':'yes'},{'text':'no'}"),
                question("OPEN", "Why", ""))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        int quizId = JsonPath.read(body, "$.id");
        mvc.perform(get("/api/v1/quizzes/" + quizId + "/edit").header("Authorization", teacher))
                .andExpect(jsonPath("$.form.questions[0].options.length()").value(1))
                .andExpect(jsonPath("$.form.questions[2].options[1].matchText").value("woof"))
                .andExpect(jsonPath("$.form.questions[4].options.length()").value(0));

        String student = ApiTestSupport.registerBearer(mvc, "STUDENT");
        String fill = take(student, quizId);
        assertThat(fill).doesNotContain("Paris");
        answer(student, quizId, fill, "'texts':['paris']");

        String ordering = take(student, quizId);
        assertThat(JsonPath.<List<String>>read(ordering, "$.question.options[*].text"))
                .containsExactlyInAnyOrder("one", "two", "three").isNotEqualTo(List.of("one", "two", "three"));
        assertThat(JsonPath.<List<Integer>>read(ordering, "$.question.options[*].id")).isEqualTo(List.of(1, 2, 3));
        answer(student, quizId, ordering, "'texts':['three','two','one']");

        String matching = take(student, quizId);
        assertThat(JsonPath.<List<String>>read(matching, "$.question.matches"))
                .containsExactlyInAnyOrder("meow", "woof");
        answer(student, quizId, matching, "'texts':['meow','woof']");

        String poll = take(student, quizId);
        answer(student, quizId, poll, "'optionIds':[" + JsonPath.read(poll, "$.question.options[0].id") + "]");
        String end = answer(student, quizId, take(student, quizId), "'texts':['Because']");

        mvc.perform(get("/api/v1/attempts/" + JsonPath.read(end, "$.attemptId")).header("Authorization", student))
                .andExpect(jsonPath("$.correctCount").value(2))
                .andExpect(jsonPath("$.incorrectCount").value(1))
                .andExpect(jsonPath("$.scorePercent").value(67))
                .andExpect(jsonPath("$.items[0].givenTexts[0]").value("paris"))
                .andExpect(jsonPath("$.items[0].correctTexts[0]").value("Paris"))
                .andExpect(jsonPath("$.items[1].givenTexts[0]").value("three"))
                .andExpect(jsonPath("$.items[1].correctTexts[0]").value("one"))
                .andExpect(jsonPath("$.items[2].givenTexts[1]").value("dog \u2192 woof"))
                .andExpect(jsonPath("$.items[3].graded").value(false))
                .andExpect(jsonPath("$.items[3].selectedAnswers[0].text").value("yes"))
                .andExpect(jsonPath("$.items[4].givenTexts[0]").value("Because"));
        mvc.perform(get("/api/v1/statistics").param("quizId", String.valueOf(quizId)).header("Authorization", teacher))
                .andExpect(jsonPath("$.hardestQuestions.length()").value(3));
    }

    @Test
    void theAnalysisFindsTheMostCommonWrongAnswers() throws Exception {
        String teacher = ApiTestSupport.registerBearer(mvc, "TEACHER");
        int quizId = JsonPath.read(save(teacher, quiz(teacher,
                "{'type':'SINGLE_CHOICE','text':'2 + 2','timeLimitSeconds':30,'correctIndex':1,"
                        + "'options':[{'text':'3'},{'text':'4'},{'text':'5'}]}",
                question("FILL_BLANK", "Capital of France", "{'text':'Paris'}"))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id");
        int[] picks = {2, 2, 0, 1, 2};
        String[] typed = {"Rome", "rome", "Oslo", "Paris", null};
        for (int i = 0; i < picks.length; i++) {
            String student = ApiTestSupport.registerBearer(mvc, "STUDENT");
            String choice = take(student, quizId);
            answer(student, quizId, choice, "'optionIds':["
                    + JsonPath.read(choice, "$.question.options[" + picks[i] + "].id") + "]");
            answer(student, quizId, take(student, quizId),
                    typed[i] == null ? "'optionIds':[]" : "'texts':['" + typed[i] + "']");
        }
        String path = "/api/v1/statistics/quizzes/" + quizId + "/questions";
        mvc.perform(get(path).header("Authorization", teacher)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].answers").value(5))
                .andExpect(jsonPath("$[0].correctPercent").value(20))
                .andExpect(jsonPath("$[0].difficulty").value("HARD"))
                .andExpect(jsonPath("$[0].options[2].count").value(3))
                .andExpect(jsonPath("$[0].topWrong.option.text").value("5"))
                .andExpect(jsonPath("$[0].topWrong.count").value(3))
                .andExpect(jsonPath("$[1].skipped").value(1))
                .andExpect(jsonPath("$[1].topWrong.texts[0]").value("Rome"))
                .andExpect(jsonPath("$[1].topWrong.count").value(2));
        mvc.perform(get(path).header("Authorization", ApiTestSupport.registerBearer(mvc, "TEACHER")))
                .andExpect(status().isForbidden());
        mvc.perform(get(path).header("Authorization", ApiTestSupport.registerBearer(mvc, "STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void eachTypeHasItsOwnRules() throws Exception {
        String teacher = ApiTestSupport.registerBearer(mvc, "TEACHER");
        save(teacher, quiz(teacher, question("FILL_BLANK", "No answers", ""))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].code").value("validation.question.optionCount"));
        save(teacher, quiz(teacher, question("MATCHING", "Half", "{'text':'a','matchText':'1'},{'text':'b'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].code").value("validation.question.matchBlank"));
        save(teacher, quiz(teacher, question("POLL", "One", "{'text':'a'}"))).andExpect(status().isBadRequest());
    }
}
