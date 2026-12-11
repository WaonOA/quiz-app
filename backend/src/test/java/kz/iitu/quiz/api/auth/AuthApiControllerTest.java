package kz.iitu.quiz.api.auth;

import com.jayway.jsonpath.JsonPath;
import kz.iitu.quiz.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiControllerTest {

    @Autowired MockMvc mvc;

    static String uniqueEmail() {
        return "u" + UUID.randomUUID().toString().substring(0, 8) + "@quiz.kz";
    }

    String register(String email, String language) throws Exception {
        String lang = language == null ? "null" : "\"" + language + "\"";
        return mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"fullName\":\"New User\",\"email\":\"" + email + "\",\"password\":\"password123\","
                                + "\"role\":\"STUDENT\",\"language\":" + lang + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void registerReturnsTokensAndSavesLanguage() throws Exception {
        String email = uniqueEmail();
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"fullName\":\"New User\",\"email\":\"" + email + "\",\"password\":\"password123\","
                                + "\"role\":\"STUDENT\",\"language\":\"kk\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.role").value("STUDENT"))
                .andExpect(jsonPath("$.user.language").value("kk"));
    }

    @Test
    void registerDuplicateEmail() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"fullName\":\"X\",\"email\":\"student1@quiz.kz\",\"password\":\"password123\",\"role\":\"STUDENT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"))
                .andExpect(jsonPath("$.fieldErrors[0].code").value("validation.email.taken"));
    }

    @Test
    void registerValidatesFields() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"fullName\":\"\",\"email\":\"bad\",\"password\":\"short\",\"role\":\"STUDENT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation.form.fixFields"));
    }

    @Test
    void loginWrongPassword() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student1@quiz.kz\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("auth.login.error"));
    }

    @Test
    void loginUnknownEmailLooksTheSame() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@quiz.kz\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("auth.login.error"));
    }

    @Test
    void loginKeepsSavedLanguage() throws Exception {
        String email = uniqueEmail();
        register(email, "en");

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\",\"language\":\"ru\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.language").value("en"));
    }

    @Test
    void firstLoginSavesCurrentLanguage() throws Exception {
        String email = uniqueEmail();
        register(email, null);

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\",\"language\":\"kk\"}"))
                .andExpect(jsonPath("$.user.language").value("kk"));
    }

    @Test
    void refreshRotatesAndLogoutRevokes() throws Exception {
        String body = ApiTestSupport.login(mvc, "student2@quiz.kz");
        String refresh = JsonPath.read(body, "$.refreshToken");

        String refreshed = mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("student2@quiz.kz"))
                .andReturn().getResponse().getContentAsString();
        String newRefresh = JsonPath.read(refreshed, "$.refreshToken");

        mvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + newRefresh + "\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + newRefresh + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("auth.token.invalid"));
    }

    @Test
    void meReturnsProfile() throws Exception {
        mvc.perform(get("/api/v1/me").header("Authorization", ApiTestSupport.bearer(mvc, "teacher@quiz.kz")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("teacher@quiz.kz"))
                .andExpect(jsonPath("$.role").value("TEACHER"))
                .andExpect(jsonPath("$.fullName").isNotEmpty());
    }

    @Test
    void patchMeChangesLanguageAndIgnoresUnsupported() throws Exception {
        String email = uniqueEmail();
        String token = "Bearer " + JsonPath.read(register(email, "ru"), "$.accessToken");

        mvc.perform(patch("/api/v1/me").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"en\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("en"));
        mvc.perform(patch("/api/v1/me").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"de\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("en"));
    }
}
