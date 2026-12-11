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

    /** Registers a new user through the API and returns "Bearer &lt;access token&gt;". */
    public static String registerBearer(MockMvc mvc, String role) throws Exception {
        String email = "u" + java.util.UUID.randomUUID().toString().substring(0, 8) + "@quiz.kz";
        String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"fullName\":\"Test User\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD
                                + "\",\"role\":\"" + role + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.accessToken");
    }

    /** A valid 1x1 PNG. */
    public static byte[] png() throws java.io.IOException {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    /** "Bearer &lt;access token&gt;" for a demo user. */
    public static String bearer(MockMvc mvc, String email) throws Exception {
        return "Bearer " + JsonPath.read(login(mvc, email), "$.accessToken");
    }
}
