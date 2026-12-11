package kz.iitu.quiz.controller;

import jakarta.servlet.http.Cookie;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.config.I18nConfig;
import kz.iitu.quiz.config.SecurityConfig;
import kz.iitu.quiz.entity.Role;
import kz.iitu.quiz.entity.User;
import kz.iitu.quiz.i18n.I18nHelper;
import kz.iitu.quiz.i18n.Messages;
import kz.iitu.quiz.i18n.Plural;
import kz.iitu.quiz.service.QuizService;
import kz.iitu.quiz.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// The slice would add an in-memory UserDetailsService next to the mocked UserService; real login needs only ours.
@WebMvcTest(controllers = {AuthController.class, DashboardController.class},
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import({SecurityConfig.class, I18nConfig.class, I18nHelper.class, Plural.class, Messages.class})
class LocalizationWebTest {

    @Autowired MockMvc mvc;

    @MockitoBean UserService userService;
    @MockitoBean QuizService quizService;

    @Test
    void loginPageIsRussianByDefault() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lang=\"ru\"")))
                .andExpect(content().string(containsString("Пароль")))
                .andExpect(content().string(containsString("Регистрация")));
    }

    @Test
    void kazakhViaParameterSetsTheCookie() throws Exception {
        mvc.perform(get("/login").param("lang", "kk"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lang=\"kk\"")))
                .andExpect(content().string(containsString("Құпиясөз")))
                .andExpect(content().string(containsString("Тіркелу")))
                .andExpect(cookie().value("lang", "kk"))
                .andExpect(cookie().maxAge("lang", 365 * 24 * 3600));
    }

    @Test
    void englishViaParameter() throws Exception {
        mvc.perform(get("/login").param("lang", "en"))
                .andExpect(content().string(containsString("Password")))
                .andExpect(content().string(not(containsString("Invalid email or password")))) // no ?error
                .andExpect(cookie().value("lang", "en"));
    }

    @Test
    void cookieAndHeaderAreUsedWithoutParameter() throws Exception {
        mvc.perform(get("/login").cookie(new Cookie("lang", "en")))
                .andExpect(content().string(containsString("Password")));
        mvc.perform(get("/login").header("Accept-Language", "kk-KZ,ru;q=0.5"))
                .andExpect(content().string(containsString("Құпиясөз")));
    }

    @Test
    void unsupportedLanguageIsIgnored() throws Exception {
        mvc.perform(get("/login").param("lang", "kz"))
                .andExpect(content().string(containsString("Пароль")))
                .andExpect(cookie().doesNotExist("lang"));
    }

    @Test
    void switcherKeepsThePageAndItsQuery() throws Exception {
        mvc.perform(get("/login?error&lang=en"))
                .andExpect(content().string(containsString("Invalid email or password.")))
                .andExpect(content().string(containsString("href=\"/login?error&amp;lang=kk\"")));
    }

    @Test
    void loginErrorIsTranslated() throws Exception {
        mvc.perform(get("/login").param("error", "").cookie(new Cookie("lang", "kk")))
                .andExpect(content().string(containsString("Электрондық пошта немесе құпиясөз қате.")));
    }

    @Test
    void registrationErrorsAreTranslated() throws Exception {
        mvc.perform(post("/register").with(csrf()).cookie(new Cookie("lang", "ru"))
                        .param("fullName", "").param("email", "not-an-email").param("password", "123")
                        .param("role", "STUDENT"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Введите полное имя.")))
                .andExpect(content().string(containsString("Введите корректный адрес электронной почты.")))
                .andExpect(content().string(containsString("Пароль должен содержать от 8 до 100 символов.")));
    }

    @Test
    void signedInUsersChoiceIsSaved() throws Exception {
        when(quizService.listCategories()).thenReturn(List.of());
        when(quizService.catalog(any())).thenReturn(List.of());
        AppUserDetails student = principal(null);

        mvc.perform(get("/dashboard").param("lang", "kk").with(user(student)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Басты бет")))
                .andExpect(content().string(not(containsString("Главная"))));

        verify(userService).updatePreferredLanguage(7L, "kk");
    }

    @Test
    void savedLanguageIsAppliedAtLogin() throws Exception {
        AppUserDetails saved = principal("en");
        when(userService.loadUserByUsername("dias@quiz.kz")).thenReturn(saved);

        mvc.perform(post("/login").with(csrf()).param("email", "dias@quiz.kz").param("password", "password123")
                        .cookie(new Cookie("lang", "ru")))
                .andExpect(redirectedUrl("/dashboard"))
                .andExpect(cookie().value("lang", "en"));
        verify(userService, never()).updatePreferredLanguage(anyLong(), any());
    }

    @Test
    void firstLoginRemembersTheCurrentLanguage() throws Exception {
        when(userService.loadUserByUsername("dias@quiz.kz")).thenReturn(principal(null));

        mvc.perform(post("/login").with(csrf()).param("email", "dias@quiz.kz").param("password", "password123")
                        .cookie(new Cookie("lang", "kk")))
                .andExpect(redirectedUrl("/dashboard"));
        verify(userService).updatePreferredLanguage(7L, "kk");
    }

    private static AppUserDetails principal(String language) {
        User user = new User("Dias", "dias@quiz.kz",
                new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode("password123"), Role.STUDENT);
        user.setId(7L);
        user.setPreferredLanguage(language);
        return new AppUserDetails(user);
    }
}
