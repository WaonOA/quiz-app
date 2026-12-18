package kz.iitu.quiz.api.search;

import com.jayway.jsonpath.JsonPath;
import kz.iitu.quiz.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SearchApiControllerTest {

    @Autowired MockMvc mvc;

    private int quiz(String teacher, String title, boolean open) throws Exception {
        int category = JsonPath.read(mvc.perform(get("/api/v1/categories").header("Authorization", teacher))
                .andReturn().getResponse().getContentAsString(), "$[0].id");
        String quiz = "{\"title\":\"" + title + "\",\"description\":\"d\",\"categoryId\":" + category
                + ",\"publicQuiz\":" + open + ",\"questions\":[{\"type\":\"SINGLE_CHOICE\",\"text\":\"Pick A\","
                + "\"timeLimitSeconds\":30,\"correctIndex\":0,\"options\":[{\"text\":\"A\"},{\"text\":\"B\"}]}]}";
        return JsonPath.read(mvc.perform(multipart("/api/v1/quizzes").file(new MockMultipartFile("quiz", "",
                        MediaType.APPLICATION_JSON_VALUE, quiz.getBytes())).param("publish", "true")
                        .header("Authorization", teacher))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private void cardSet(String owner, String title, boolean shared) throws Exception {
        mvc.perform(post("/api/v1/card-sets").header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"description\":\"\",\"shared\":" + shared
                                + ",\"cards\":[{\"term\":\"t\",\"definition\":\"d\"}]}"))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void everyoneFindsWhatTheyMayOpenInQuizzesCardSetsAndClasses() throws Exception {
        String word = "Zq" + UUID.randomUUID().toString().substring(0, 6);
        String teacher = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String student = ApiTestSupport.registerBearer(mvc, "STUDENT");
        quiz(teacher, word + " open quiz", true);
        quiz(teacher, word + " closed quiz", false);
        quiz(teacher, "Unrelated", true);
        cardSet(teacher, word + " public set", true);
        cardSet(teacher, word + " private set", false);
        int classId = JsonPath.read(mvc.perform(post("/api/v1/classes").header("Authorization", teacher)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + word + " class\"}"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        java.util.List<String> codes = JsonPath.read(mvc.perform(get("/api/v1/classes").header("Authorization", teacher))
                .andReturn().getResponse().getContentAsString(), "$[?(@.id == " + classId + ")].joinCode");
        String code = codes.get(0);
        mvc.perform(post("/api/v1/classes/join").header("Authorization", student)
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}"));

        String query = word.toLowerCase();
        mvc.perform(get("/api/v1/search").param("q", query).header("Authorization", teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quizzes[*].title").value(containsInAnyOrder(word + " open quiz", word + " closed quiz")))
                .andExpect(jsonPath("$.myQuizIds.length()").value(2))
                .andExpect(jsonPath("$.cardSets[*].title").value(containsInAnyOrder(word + " public set", word + " private set")))
                .andExpect(jsonPath("$.classes[*].name").value(containsInAnyOrder(word + " class")));
        mvc.perform(get("/api/v1/search").param("q", query).header("Authorization", student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quizzes[*].title").value(containsInAnyOrder(word + " open quiz")))
                .andExpect(jsonPath("$.myQuizIds.length()").value(0))
                .andExpect(jsonPath("$.cardSets[*].title").value(containsInAnyOrder(word + " public set")))
                .andExpect(jsonPath("$.classes[*].name").value(containsInAnyOrder(word + " class")));
        // Another student sees the open things but not the class.
        mvc.perform(get("/api/v1/search").param("q", query)
                        .header("Authorization", ApiTestSupport.registerBearer(mvc, "STUDENT")))
                .andExpect(jsonPath("$.quizzes.length()").value(1))
                .andExpect(jsonPath("$.classes.length()").value(0));
    }

    @Test
    void aQueryShorterThanTwoLettersFindsNothing() throws Exception {
        mvc.perform(get("/api/v1/search").param("q", " a ")
                        .header("Authorization", ApiTestSupport.registerBearer(mvc, "TEACHER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quizzes.length()").value(0))
                .andExpect(jsonPath("$.cardSets.length()").value(0))
                .andExpect(jsonPath("$.classes.length()").value(0));
    }

    @Test
    void searchNeedsAnAccount() throws Exception {
        mvc.perform(get("/api/v1/search").param("q", "algebra")).andExpect(status().isUnauthorized());
    }
}
