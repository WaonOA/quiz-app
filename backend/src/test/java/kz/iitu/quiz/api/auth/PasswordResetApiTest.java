package kz.iitu.quiz.api.auth;

import com.jayway.jsonpath.JsonPath;
import kz.iitu.quiz.service.PasswordResetMailer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PasswordResetApiTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    PasswordResetMailer mailer;

    @Test
    void aLinkSetsANewPasswordOnceAndSignsOutEverywhere() throws Exception {
        String email = UUID.randomUUID() + "@quiz.test";
        String refresh = JsonPath.read(call("register", "{\"fullName\":\"Aru\",\"email\":\"" + email
                + "\",\"password\":\"first-pass\",\"role\":\"STUDENT\",\"language\":\"kk\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.refreshToken");

        call("forgot-password", "{\"email\":\"" + email + "\"}").andExpect(status().isNoContent());
        call("forgot-password", "{\"email\":\"" + email + "\"}").andExpect(status().isNoContent());
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailer, times(1)).send(eq(email), eq("kk"), token.capture());

        String reset = "{\"token\":\"" + token.getValue() + "\",\"newPassword\":\"second-pass\"}";
        call("reset-password", reset.replace("second-pass", "short")).andExpect(status().isBadRequest());
        call("reset-password", reset).andExpect(status().isNoContent());
        call("reset-password", reset).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.reset.invalid"));

        call("login", "{\"email\":\"" + email + "\",\"password\":\"first-pass\"}").andExpect(status().isUnauthorized());
        call("login", "{\"email\":\"" + email + "\",\"password\":\"second-pass\"}").andExpect(status().isOk());
        call("refresh", "{\"refreshToken\":\"" + refresh + "\"}").andExpect(status().isUnauthorized());
    }

    @Test
    void anUnknownEmailGetsTheSameAnswer() throws Exception {
        call("forgot-password", "{\"email\":\"nobody@quiz.test\"}").andExpect(status().isNoContent());
        verify(mailer, never()).send(any(), any(), any());
        call("reset-password", "{\"token\":\"made-up\",\"newPassword\":\"second-pass\"}").andExpect(status().isConflict());
    }

    private ResultActions call(String path, String json) throws Exception {
        return mvc.perform(post("/api/v1/auth/" + path).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
