package kz.iitu.quiz.api.me;

import com.jayway.jsonpath.JsonPath;
import kz.iitu.quiz.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProfileApiTest {

    @Autowired MockMvc mvc;

    String teacher;
    String student;
    int teacherId;

    @BeforeEach
    void setUp() throws Exception {
        teacher = ApiTestSupport.registerBearer(mvc, "TEACHER");
        student = ApiTestSupport.registerBearer(mvc, "STUDENT");
        teacherId = JsonPath.read(body(mvc.perform(get("/api/v1/me").header("Authorization", teacher))), "$.id");
    }

    @Test
    void statusAboutAndCoverAreSavedAndChecked() throws Exception {
        send(put("/api/v1/me/profile"), teacher, "{'status':'  Преподаю Java  ','bio':'IITU, 5 лет','cover':'ocean'}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Преподаю Java"))
                .andExpect(jsonPath("$.bio").value("IITU, 5 лет"))
                .andExpect(jsonPath("$.cover").value("ocean"));
        mvc.perform(get("/api/v1/me").header("Authorization", teacher))
                .andExpect(jsonPath("$.status").value("Преподаю Java"));

        send(put("/api/v1/me/profile"), teacher, "{'status':'" + "x".repeat(81) + "','bio':'','cover':'rainbow'}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='status')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='cover')]").exists());
        send(put("/api/v1/me/profile"), teacher, "{'status':'','bio':'" + "y".repeat(301) + "','cover':null}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='bio')]").exists());

        // Empty text clears the field.
        send(put("/api/v1/me/profile"), teacher, "{'status':' ','bio':'','cover':null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").isEmpty())
                .andExpect(jsonPath("$.cover").isEmpty());
    }

    @Test
    void anUploadedPictureReplacesTheAvatarAndCanBeRemoved() throws Exception {
        String url = JsonPath.read(body(mvc.perform(multipart("/api/v1/me/avatar-image")
                        .file(new MockMultipartFile("file", "me.png", "image/png", ApiTestSupport.png()))
                        .header("Authorization", student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarImage", startsWith("/uploads/")))), "$.avatarImage");
        mvc.perform(get(url)).andExpect(status().isOk());

        mvc.perform(multipart("/api/v1/me/avatar-image")
                        .file(new MockMultipartFile("file", "me.txt", "text/plain", "hello".getBytes()))
                        .header("Authorization", student))
                .andExpect(status().isBadRequest());

        // Picking a ready-made avatar drops the picture.
        send(put("/api/v1/me/avatar"), student, "{'avatar':'🦊'}")
                .andExpect(jsonPath("$.avatar").value("🦊"))
                .andExpect(jsonPath("$.avatarImage").isEmpty());

        mvc.perform(multipart("/api/v1/me/avatar-image")
                .file(new MockMultipartFile("file", "me.png", "image/png", ApiTestSupport.png()))
                .header("Authorization", student)).andExpect(status().isOk());
        mvc.perform(delete("/api/v1/me/avatar-image").header("Authorization", student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarImage").isEmpty());
    }

    @Test
    void anyoneSignedInSeesAPublicProfileWithOnlyPublicWork() throws Exception {
        send(put("/api/v1/me/profile"), teacher, "{'status':'Java','bio':'Привет','cover':'sunset'}");
        int category = JsonPath.read(body(mvc.perform(get("/api/v1/categories").header("Authorization", teacher))),
                "$[0].id");
        quiz(category, "Open quiz", true, true);
        quiz(category, "Closed quiz", false, true);
        quiz(category, "Draft quiz", true, false);
        set("Open set", true);
        set("My notes", false);

        mvc.perform(get("/api/v1/users/" + teacherId).header("Authorization", student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Test User"))
                .andExpect(jsonPath("$.role").value("TEACHER"))
                .andExpect(jsonPath("$.status").value("Java"))
                .andExpect(jsonPath("$.bio").value("Привет"))
                .andExpect(jsonPath("$.cover").value("sunset"))
                .andExpect(jsonPath("$.memberSince").exists())
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.quizzes.length()").value(1))
                .andExpect(jsonPath("$.quizzes[0].title").value("Open quiz"))
                .andExpect(jsonPath("$.quizzes[0].authorId").value(teacherId))
                .andExpect(jsonPath("$.cardSets.length()").value(1))
                .andExpect(jsonPath("$.cardSets[0].title").value("Open set"))
                .andExpect(jsonPath("$.cardSets[0].ownerId").value(teacherId));

        mvc.perform(get("/api/v1/users/999999").header("Authorization", student)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/users/" + teacherId)).andExpect(status().isUnauthorized());
    }

    private void quiz(int category, String title, boolean open, boolean publish) throws Exception {
        String json = ("{'title':'" + title + "','description':'d','categoryId':" + category + ",'publicQuiz':" + open
                + ",'questions':[{'type':'SINGLE_CHOICE','text':'Pick A','timeLimitSeconds':30,'correctIndex':0,"
                + "'options':[{'text':'A'},{'text':'B'}]}]}").replace('\'', '"');
        mvc.perform(multipart("/api/v1/quizzes").file(new MockMultipartFile("quiz", "",
                        MediaType.APPLICATION_JSON_VALUE, json.getBytes())).param("publish", String.valueOf(publish))
                .header("Authorization", teacher)).andExpect(status().isOk());
    }

    private void set(String title, boolean shared) throws Exception {
        send(post("/api/v1/card-sets"), teacher, "{'title':'" + title + "','description':'','shared':" + shared
                + ",'cards':[{'term':'cat','definition':'кот'}]}").andExpect(status().isCreated());
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token, String json) throws Exception {
        return mvc.perform(request.header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json.replace('\'', '"')));
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }
}
