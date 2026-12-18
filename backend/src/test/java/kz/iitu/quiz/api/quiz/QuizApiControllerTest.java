package kz.iitu.quiz.api.quiz;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class QuizApiControllerTest {

    @Autowired MockMvc mvc;
    @Autowired QuizRepository quizRepository;

    Integer categoryId(String token) throws Exception {
        String body = mvc.perform(get("/api/v1/categories").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").isNumber())
                .andExpect(jsonPath("$[0].code").exists())
                .andExpect(jsonPath("$[0].name").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$[0].id");
    }

    static String quizJson(int categoryId, int questions) {
        StringBuilder q = new StringBuilder();
        for (int i = 0; i < questions; i++) {
            if (i > 0) q.append(',');
            q.append("{\"type\":\"SINGLE_CHOICE\",\"text\":\"Question ").append(i)
                    .append("\",\"timeLimitSeconds\":30,\"correctIndex\":0,\"options\":[{\"text\":\"A\"},{\"text\":\"B\"}]}");
        }
        return "{\"title\":\"API quiz\",\"description\":\"d\",\"categoryId\":" + categoryId
                + ",\"publicQuiz\":true,\"questions\":[" + q + "]}";
    }

    static MockMultipartFile quizPart(String json) {
        return new MockMultipartFile("quiz", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes());
    }

    /** Saves a quiz as a fresh teacher; returns [token, quizId]. */
    Object[] createQuiz(boolean publish, int questions) throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String body = mvc.perform(multipart("/api/v1/quizzes").file(quizPart(quizJson(categoryId(token), questions)))
                        .param("publish", String.valueOf(publish)).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.joinCode").value(org.hamcrest.Matchers.matchesPattern("\\d{6}")))
                .andExpect(jsonPath("$.status").value(publish ? "PUBLISHED" : "DRAFT"))
                .andReturn().getResponse().getContentAsString();
        return new Object[]{token, ((Number) JsonPath.read(body, "$.id")).longValue(), JsonPath.read(body, "$.joinCode")};
    }

    @Test
    void catalogReturnsOnlyPublishedPublic() throws Exception {
        Long draftId = (Long) createQuiz(false, 1)[1];
        String student = ApiTestSupport.bearer(mvc, "student1@quiz.kz");

        String body = mvc.perform(get("/api/v1/quizzes").header("Authorization", student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].title").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(body, "$.items[*].id");
        List<String> statuses = JsonPath.read(body, "$.items[*].status");

        assertThat(ids).doesNotContain(draftId.intValue());
        assertThat(statuses).containsOnly("PUBLISHED");
    }

    @Test
    void mineListsTeachersOwnQuizzes() throws Exception {
        Object[] created = createQuiz(false, 1);

        mvc.perform(get("/api/v1/quizzes/mine").header("Authorization", (String) created[0]))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(((Long) created[1]).intValue()));
    }

    @Test
    void studentCannotCreateQuiz() throws Exception {
        String student = ApiTestSupport.bearer(mvc, "student1@quiz.kz");

        mvc.perform(multipart("/api/v1/quizzes").file(quizPart(quizJson(1, 1))).header("Authorization", student))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("error.403.text"));
        mvc.perform(get("/api/v1/quizzes/mine").header("Authorization", student))
                .andExpect(status().isForbidden());
    }

    @Test
    void teacherCannotEditForeignQuiz() throws Exception {
        Long quizId = (Long) createQuiz(false, 1)[1];
        String other = ApiTestSupport.registerBearer(mvc, "TEACHER");

        mvc.perform(get("/api/v1/quizzes/" + quizId + "/edit").header("Authorization", other))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("error.quiz.notAuthor"));
        mvc.perform(multipart(HttpMethod.PUT, "/api/v1/quizzes/" + quizId).file(quizPart(quizJson(1, 1)))
                        .header("Authorization", other))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("error.quiz.notAuthor"));
    }

    @Test
    void saveWithImageStoresItAndEditReturnsForm() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String body = mvc.perform(multipart("/api/v1/quizzes").file(quizPart(quizJson(categoryId(token), 1)))
                        .file(new MockMultipartFile("image-0", "a.png", "image/png", ApiTestSupport.png()))
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(body, "$.id");

        mvc.perform(get("/api/v1/quizzes/" + id + "/edit").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quiz.id").value(id))
                .andExpect(jsonPath("$.form.title").value("API quiz"))
                .andExpect(jsonPath("$.form.questions[0].imageUrl", startsWith("/uploads/")))
                .andExpect(jsonPath("$.form.questions[0].options[0].text").value("A"));
    }

    @Test
    void updateKeepsIdAndPublishes() throws Exception {
        Object[] created = createQuiz(false, 1);
        String token = (String) created[0];
        Long id = (Long) created[1];

        mvc.perform(multipart(HttpMethod.PUT, "/api/v1/quizzes/" + id).file(quizPart(quizJson(categoryId(token), 2)))
                        .param("publish", "true").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.intValue()))
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    @Test
    void publishWithoutQuestionsFails() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "TEACHER");

        mvc.perform(multipart("/api/v1/quizzes").file(quizPart(quizJson(categoryId(token), 0)))
                        .param("publish", "true").header("Authorization", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation.form.fixFields"))
                .andExpect(jsonPath("$.fieldErrors").isNotEmpty());
    }

    @Test
    void invalidFormReturnsFieldErrors() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "TEACHER");

        mvc.perform(multipart("/api/v1/quizzes").file(quizPart("{\"title\":\"\",\"questions\":[]}"))
                        .header("Authorization", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", org.hamcrest.Matchers.hasItem("title")));
    }

    @Test
    void validationErrorsAreKeysWithArgsNotTexts() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "TEACHER");

        mvc.perform(multipart("/api/v1/quizzes").file(quizPart("{\"title\":\"" + "x".repeat(151) + "\",\"questions\":[]}"))
                        .header("Authorization", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'title')].code").value(org.hamcrest.Matchers.hasItem("validation.title.tooLong")))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'title')].args[1]").value(org.hamcrest.Matchers.hasItem(150)));
    }

    @Test
    void newFormHasDefaults() throws Exception {
        mvc.perform(get("/api/v1/quizzes/new-form").header("Authorization", ApiTestSupport.registerBearer(mvc, "TEACHER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicQuiz").value(true));
    }

    @Test
    void joinByCode() throws Exception {
        Object[] created = createQuiz(true, 1);
        String student = ApiTestSupport.bearer(mvc, "student1@quiz.kz");

        mvc.perform(post("/api/v1/quizzes/join").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + created[2] + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quizId").value(((Long) created[1]).intValue()));
        mvc.perform(post("/api/v1/quizzes/join").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"000000\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").isNotEmpty());
    }

    @Test
    void copyMakesADraftWithANewCodeAndItsOwnImages() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String body = mvc.perform(multipart("/api/v1/quizzes").file(quizPart(quizJson(categoryId(token), 2)))
                        .file(new MockMultipartFile("image-0", "a.png", "image/png", ApiTestSupport.png()))
                        .param("publish", "true").header("Authorization", token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(body, "$.id");
        String code = JsonPath.read(body, "$.joinCode");
        String original = mvc.perform(get("/api/v1/quizzes/" + id + "/edit").header("Authorization", token))
                .andReturn().getResponse().getContentAsString();
        String originalImage = JsonPath.read(original, "$.form.questions[0].imageUrl");

        String copy = mvc.perform(post("/api/v1/quizzes/" + id + "/copy").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.joinCode").value(org.hamcrest.Matchers.not(code)))
                .andReturn().getResponse().getContentAsString();
        int copyId = JsonPath.read(copy, "$.id");
        assertThat(copyId).isNotEqualTo(id);

        mvc.perform(get("/api/v1/quizzes/" + copyId + "/edit").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.form.title").value("API quiz"))
                .andExpect(jsonPath("$.form.questions.length()").value(2))
                .andExpect(jsonPath("$.form.questions[1].text").value("Question 1"))
                .andExpect(jsonPath("$.form.questions[0].options[0].text").value("A"))
                .andExpect(jsonPath("$.form.questions[0].correctIndex").value(0))
                .andExpect(jsonPath("$.form.questions[0].imageUrl", startsWith("/uploads/")))
                .andExpect(jsonPath("$.form.questions[0].imageUrl").value(org.hamcrest.Matchers.not(originalImage)));
    }

    @Test
    void onlyTheAuthorCanCopy() throws Exception {
        Long quizId = (Long) createQuiz(true, 1)[1];
        String other = ApiTestSupport.registerBearer(mvc, "TEACHER");
        mvc.perform(post("/api/v1/quizzes/" + quizId + "/copy").header("Authorization", other))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("error.quiz.notAuthor"));
        String student = ApiTestSupport.bearer(mvc, "student1@quiz.kz");
        mvc.perform(post("/api/v1/quizzes/" + quizId + "/copy").header("Authorization", student))
                .andExpect(status().isForbidden());
    }

    @Test
    void authorDeletesAQuizWithoutAttempts() throws Exception {
        Object[] created = createQuiz(true, 2);
        String token = (String) created[0];
        mvc.perform(delete("/api/v1/quizzes/" + created[1]).header("Authorization", token))
                .andExpect(status().isNoContent());
        assertThat(quizRepository.findById((Long) created[1])).isEmpty();
        mvc.perform(get("/api/v1/quizzes/" + created[1] + "/edit").header("Authorization", token))
                .andExpect(status().isNotFound());
    }

    @Test
    void aQuizWithAttemptsCannotBeDeleted() throws Exception {
        Object[] created = createQuiz(true, 1);
        String student = ApiTestSupport.bearer(mvc, "student1@quiz.kz");
        mvc.perform(get("/api/v1/quizzes/" + created[1] + "/take").header("Authorization", student))
                .andExpect(status().isOk());

        mvc.perform(delete("/api/v1/quizzes/" + created[1]).header("Authorization", (String) created[0]))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.quiz.hasAttempts"));
        assertThat(quizRepository.findById((Long) created[1])).isPresent();
    }

    @Test
    void onlyTheAuthorCanDelete() throws Exception {
        Long quizId = (Long) createQuiz(false, 1)[1];
        String other = ApiTestSupport.registerBearer(mvc, "TEACHER");
        mvc.perform(delete("/api/v1/quizzes/" + quizId).header("Authorization", other))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("error.quiz.notAuthor"));
        mvc.perform(delete("/api/v1/quizzes/" + quizId)
                        .header("Authorization", ApiTestSupport.bearer(mvc, "student1@quiz.kz")))
                .andExpect(status().isForbidden());
        assertThat(quizRepository.findById(quizId)).isPresent();
    }

    @Test
    void shuffleAndTheAttemptLimitAreSavedAndValidated() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String json = quizJson(categoryId(token), 1).replace("\"publicQuiz\":true",
                "\"publicQuiz\":true,\"shuffleQuestions\":true,\"maxAttempts\":2");
        String body = mvc.perform(multipart("/api/v1/quizzes").file(quizPart(json))
                        .param("publish", "true").header("Authorization", token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(body, "$.id");
        mvc.perform(get("/api/v1/quizzes/" + id + "/edit").header("Authorization", token))
                .andExpect(jsonPath("$.form.shuffleQuestions").value(true))
                .andExpect(jsonPath("$.form.maxAttempts").value(2));

        String tooMany = quizJson(categoryId(token), 1).replace("\"publicQuiz\":true",
                "\"publicQuiz\":true,\"maxAttempts\":0");
        mvc.perform(multipart("/api/v1/quizzes").file(quizPart(tooMany)).param("publish", "true")
                        .header("Authorization", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("maxAttempts"))
                .andExpect(jsonPath("$.fieldErrors[0].code").value("validation.maxAttempts.range"));
    }

    @Test
    void aStudentWhoUsedAllAttemptsGetsAClearRefusal() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String json = quizJson(categoryId(token), 1).replace("\"publicQuiz\":true",
                "\"publicQuiz\":true,\"maxAttempts\":1");
        int id = JsonPath.read(mvc.perform(multipart("/api/v1/quizzes").file(quizPart(json))
                        .param("publish", "true").header("Authorization", token))
                .andReturn().getResponse().getContentAsString(), "$.id");
        String student = ApiTestSupport.registerBearer(mvc, "STUDENT");
        String take = mvc.perform(get("/api/v1/quizzes/" + id + "/take").header("Authorization", student))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int attemptId = JsonPath.read(take, "$.question.attemptId");
        mvc.perform(post("/api/v1/attempts/" + attemptId + "/exit").header("Authorization", student))
                .andExpect(status().is2xxSuccessful());

        mvc.perform(get("/api/v1/quizzes/" + id + "/take").header("Authorization", student))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.quiz.noAttemptsLeft"))
                .andExpect(jsonPath("$.args[0]").value(1));
    }

    @Test
    void catalogComesInPagesAndSearchesOnTheServer() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String marker = "Paging" + java.util.UUID.randomUUID().toString().substring(0, 6);
        for (int i = 0; i < 3; i++) {
            String json = quizJson(categoryId(token), 1).replace("API quiz", marker + " " + i);
            mvc.perform(multipart("/api/v1/quizzes").file(quizPart(json)).param("publish", "true")
                    .header("Authorization", token)).andExpect(status().isOk());
        }
        String student = ApiTestSupport.bearer(mvc, "student1@quiz.kz");

        mvc.perform(get("/api/v1/quizzes").param("q", marker.toLowerCase()).param("size", "2")
                        .header("Authorization", student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.totalItems").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items[0].title").value(marker + " 2"));
        mvc.perform(get("/api/v1/quizzes").param("q", marker).param("size", "2").param("page", "1")
                        .header("Authorization", student))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].title").value(marker + " 0"));
        mvc.perform(get("/api/v1/quizzes").param("size", "500").header("Authorization", student))
                .andExpect(jsonPath("$.size").value(50));
    }

    @Test
    void popularQuizzesAreThePublicOnesTakenMostOften() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "TEACHER");
        int category = categoryId(token);
        int twice = publish(token, quizJson(category, 1));
        int once = publish(token, quizJson(category, 1));
        int never = publish(token, quizJson(category, 1));
        int hidden = publish(token, quizJson(category, 1).replace("\"publicQuiz\":true", "\"publicQuiz\":false"));
        for (int quiz : List.of(twice, twice, once, hidden, hidden, hidden)) {
            finish(ApiTestSupport.registerBearer(mvc, "STUDENT"), quiz);
        }
        start(never); // started only: an attempt that was not finished does not count
        String student = ApiTestSupport.bearer(mvc, "student1@quiz.kz");
        String body = mvc.perform(get("/api/v1/quizzes/popular").param("limit", "50").header("Authorization", student))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(body, "$[*].quiz.id");
        List<Integer> mine = ids.stream().filter(id -> List.of(twice, once, never, hidden).contains(id)).toList();
        assertThat(mine).containsExactly(twice, once);
        assertThat(JsonPath.<List<Integer>>read(body, "$[?(@.quiz.id == " + twice + ")].plays")).containsExactly(2);
        mvc.perform(get("/api/v1/quizzes/popular").param("limit", "1").header("Authorization", student))
                .andExpect(jsonPath("$.length()").value(1));
    }

    private void start(int quizId) throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/quizzes/" + quizId + "/take")
                .header("Authorization", ApiTestSupport.registerBearer(mvc, "STUDENT"))).andExpect(status().isOk());
    }

    /** Answers the only question of the quiz, which finishes the attempt. */
    private void finish(String student, int quizId) throws Exception {
        String code = quizRepository.findById((long) quizId).orElseThrow().getJoinCode();
        String take = mvc.perform(MockMvcRequestBuilders.get("/api/v1/quizzes/" + quizId + "/take").param("code", code)
                .header("Authorization", student)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/v1/quizzes/" + quizId + "/take").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attemptId\":" + JsonPath.read(take, "$.question.attemptId") + ",\"questionId\":"
                                + JsonPath.read(take, "$.question.questionId") + ",\"optionIds\":["
                                + JsonPath.read(take, "$.question.options[0].id") + "]}"))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void anExplanationIsShownInTheResultButNeverWhileTaking() throws Exception {
        String token = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String json = quizJson(categoryId(token), 1).replace("\"timeLimitSeconds\":30",
                "\"timeLimitSeconds\":30,\"explanation\":\"  Because A is first  \"");
        int id = JsonPath.read(mvc.perform(multipart("/api/v1/quizzes").file(quizPart(json))
                        .param("publish", "true").header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(get("/api/v1/quizzes/" + id + "/edit").header("Authorization", token))
                .andExpect(jsonPath("$.form.questions[0].explanation").value("Because A is first"));
        int copyId = JsonPath.read(mvc.perform(post("/api/v1/quizzes/" + id + "/copy").header("Authorization", token))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(get("/api/v1/quizzes/" + copyId + "/edit").header("Authorization", token))
                .andExpect(jsonPath("$.form.questions[0].explanation").value("Because A is first"));

        String student = ApiTestSupport.registerBearer(mvc, "STUDENT");
        String take = mvc.perform(get("/api/v1/quizzes/" + id + "/take").header("Authorization", student))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(take).doesNotContain("Because A is first").doesNotContain("explanation");
        int attemptId = JsonPath.read(take, "$.question.attemptId");
        int questionId = JsonPath.read(take, "$.question.questionId");
        int optionId = JsonPath.read(take, "$.question.options[0].id");
        mvc.perform(post("/api/v1/quizzes/" + id + "/take").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"attemptId\":" + attemptId
                                + ",\"questionId\":" + questionId + ",\"optionIds\":[" + optionId + "]}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/attempts/" + attemptId).header("Authorization", student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].explanation").value("Because A is first"));
    }

    @Test
    void theBankHasOwnAndPublicQuestionsButNotPrivateOnes() throws Exception {
        String author = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String open = quizJson(categoryId(author), 1).replace("Question 0", "Bankable openly");
        String hidden = quizJson(categoryId(author), 1).replace("Question 0", "Bankable secret")
                .replace("\"publicQuiz\":true", "\"publicQuiz\":false");
        for (String json : java.util.List.of(open, hidden)) {
            mvc.perform(multipart("/api/v1/quizzes").file(quizPart(json))
                            .file(new MockMultipartFile("image-0", "a.png", "image/png", ApiTestSupport.png()))
                            .param("publish", "true").header("Authorization", author)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/questions").param("q", "BANKABLE").header("Authorization", author))
                .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].own").value(true));

        String other = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String body = mvc.perform(get("/api/v1/questions").param("q", "bankable").header("Authorization", other))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].question.text").value("Bankable openly"))
                .andExpect(jsonPath("$[0].question.correctIndex").value(0))
                .andExpect(jsonPath("$[0].question.id").isEmpty())
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/v1/questions").param("own", "true").header("Authorization", other))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/questions").header("Authorization", ApiTestSupport.registerBearer(mvc, "STUDENT")))
                .andExpect(status().isForbidden());

        // A question taken from the bank gets its own copy of the picture.
        int sourceId = JsonPath.read(body, "$[0].id");
        String image = JsonPath.read(body, "$[0].question.imageUrl");
        String reuse = quizJson(categoryId(other), 1).replace("\"timeLimitSeconds\":30",
                "\"timeLimitSeconds\":30,\"sourceId\":" + sourceId);
        int id = JsonPath.read(mvc.perform(multipart("/api/v1/quizzes").file(quizPart(reuse))
                        .header("Authorization", other)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(get("/api/v1/quizzes/" + id + "/edit").header("Authorization", other))
                .andExpect(jsonPath("$.form.questions[0].imageUrl").value(org.hamcrest.Matchers.startsWith("/uploads/")))
                .andExpect(jsonPath("$.form.questions[0].imageUrl").value(org.hamcrest.Matchers.not(image)));
    }

    @Test
    void aLessonWithASlideIsTakenAndStudiedWithCards() throws Exception {
        String author = ApiTestSupport.registerBearer(mvc, "TEACHER");
        String json = quizJson(categoryId(author), 1).replace("\"questions\":[",
                "\"questions\":[{\"type\":\"SLIDE\",\"text\":\"Intro\",\"explanation\":\"Read first\",\"timeLimitSeconds\":30,\"options\":[]},");
        int closed = publish(author, json);
        int open = publish(author, json.replace("\"publicQuiz\":true", "\"publicQuiz\":true,\"flashcards\":true"));
        String student = ApiTestSupport.registerBearer(mvc, "STUDENT");
        mvc.perform(get("/api/v1/quizzes/" + closed + "/cards").header("Authorization", student))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("error.quiz.noCards"));
        mvc.perform(get("/api/v1/quizzes/" + closed + "/cards").header("Authorization", author)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/quizzes/" + open + "/cards").header("Authorization", student))
                .andExpect(jsonPath("$.cards.length()").value(1))
                .andExpect(jsonPath("$.cards[0].answers.length()").value(1));

        String take = mvc.perform(get("/api/v1/quizzes/" + open + "/take").header("Authorization", student))
                .andExpect(jsonPath("$.question.type").value("SLIDE"))
                .andExpect(jsonPath("$.question.body").value("Read first"))
                .andReturn().getResponse().getContentAsString();
        int attemptId = JsonPath.read(take, "$.question.attemptId");
        int slideId = JsonPath.read(take, "$.question.questionId");
        mvc.perform(post("/api/v1/quizzes/" + open + "/take").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attemptId\":" + attemptId + ",\"questionId\":" + slideId + ",\"optionIds\":[]}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/quizzes/" + open + "/take").header("Authorization", student))
                .andExpect(jsonPath("$.question.type").value("SINGLE_CHOICE"))
                .andExpect(jsonPath("$.question.body").isEmpty());
    }

    private int publish(String author, String json) throws Exception {
        return JsonPath.read(mvc.perform(multipart("/api/v1/quizzes").file(quizPart(json)).param("publish", "true")
                        .header("Authorization", author)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }
}
