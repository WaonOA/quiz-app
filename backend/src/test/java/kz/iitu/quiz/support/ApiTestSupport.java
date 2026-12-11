package kz.iitu.quiz.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Helpers for API integration tests (demo users from DataInitializer, password "password123"). */
public final class ApiTestSupport {

    public static final String PASSWORD = "password123";

    private ApiTestSupport() {
    }

    /** Logs in through the API and returns the response body. */
    public static String login(MockMvc mvc, String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** "Bearer &lt;access token&gt;" for a demo user. */
    public static String bearer(MockMvc mvc, String email) throws Exception {
        return "Bearer " + JsonPath.read(login(mvc, email), "$.accessToken");
    }
}
