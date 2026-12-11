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
    void pagesStillUseFormLogin() throws Exception {
        mvc.perform(get("/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
}
