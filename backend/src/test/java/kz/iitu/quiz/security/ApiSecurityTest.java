package kz.iitu.quiz.security;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Duration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiSecurityTest {

    @Autowired MockMvc mvc;
    @Autowired JwtService jwtService;
    @Autowired JwtProperties jwtProperties;
    @Autowired UserRepository userRepository;

    AppUserDetails teacher() {
        return new AppUserDetails(userRepository.findByEmailIgnoreCase("teacher@quiz.kz").orElseThrow());
    }

    @Test
    void apiWithoutTokenReturns401Json() throws Exception {
        mvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("auth.token.invalid"));
    }

    @Test
    void apiWithExpiredTokenReturns401Json() throws Exception {
        // Same key, issued an hour ago: the 15-minute token has expired.
        JwtService expired = new JwtService(jwtProperties, Clock.offset(Clock.systemUTC(), Duration.ofHours(-1)));

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + expired.issueAccessToken(teacher())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("auth.token.invalid"));
    }

    @Test
    void apiWithGarbageTokenReturns401Json() throws Exception {
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("auth.token.invalid"));
    }

    @Test
    void apiWithValidTokenPassesAuthentication() throws Exception {
        // No such endpoint yet: anything but 401/403 means the token was accepted.
        mvc.perform(get("/api/v1/does-not-exist").header("Authorization", "Bearer " + jwtService.issueAccessToken(teacher())))
                .andExpect(status().isNotFound());
    }

    @Test
    void staleBearerHeaderDoesNotBreakPublicAuthEndpoints() throws Exception {
        JwtService expired = new JwtService(jwtProperties, Clock.offset(Clock.systemUTC(), Duration.ofHours(-1)));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .header("Authorization", "Bearer " + expired.issueAccessToken(teacher()))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"teacher@quiz.kz\",\"password\":\"password123\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void uploadsArePublic() throws Exception {
        java.nio.file.Path dir = java.nio.file.Paths.get("target/test-uploads");
        java.nio.file.Files.createDirectories(dir);
        java.nio.file.Files.write(dir.resolve("public-test.png"), kz.iitu.quiz.support.ApiTestSupport.png());

        mvc.perform(get("/uploads/public-test.png"))
                .andExpect(status().isOk());
    }

    @Test
    void openApiDescribesTheApi() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/quizzes']").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
    }

    @Test
    void corsAllowsTheConfiguredFrontendOrigin() throws Exception {
        mvc.perform(options("/api/v1/me").header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void corsRejectsOtherOrigins() throws Exception {
        mvc.perform(options("/api/v1/me").header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void oldPageUrlsAnswer401JsonWithoutRedirect() throws Exception {
        for (var request : java.util.List.of(get("/dashboard"), get("/login"),
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/login"))) {
            mvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(org.springframework.http.MediaType.APPLICATION_JSON))
                    .andExpect(header().doesNotExist("Location"));
        }
    }

    @Test
    void publicResourcesNeedNoToken() throws Exception {
        mvc.perform(get("/images/demo/triangle.png"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void unknownPathWithTokenIsNotAPage() throws Exception {
        int status = mvc.perform(get("/quizzes/new").header("Authorization", "Bearer " + jwtService.issueAccessToken(teacher())))
                .andExpect(content().contentTypeCompatibleWith(org.springframework.http.MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getStatus();
        org.assertj.core.api.Assertions.assertThat(status).isIn(403, 404);
    }
}
