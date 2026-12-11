package kz.iitu.quiz.controller;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.config.SecurityConfig;
import kz.iitu.quiz.dto.QuizForm;
import kz.iitu.quiz.entity.Role;
import kz.iitu.quiz.entity.User;
import kz.iitu.quiz.service.AttemptService;
import kz.iitu.quiz.service.QuizService;
import kz.iitu.quiz.service.StatisticsService;
import kz.iitu.quiz.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {DashboardController.class, QuizController.class,
        StatisticsController.class, AttemptController.class})
@Import({SecurityConfig.class, kz.iitu.quiz.config.I18nConfig.class, kz.iitu.quiz.i18n.I18nHelper.class,
        kz.iitu.quiz.i18n.Plural.class, kz.iitu.quiz.i18n.Messages.class})
class SecurityAccessTest {

    @Autowired MockMvc mvc;

    @MockitoBean QuizService quizService;
    @MockitoBean StatisticsService statisticsService;
    @MockitoBean AttemptService attemptService;
    @MockitoBean UserService userService;

    @Test
    void anonymousIsRedirectedToLogin() throws Exception {
        mvc.perform(get("/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mvc.perform(get("/quizzes/new"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void studentCannotCreateQuiz() throws Exception {
        mvc.perform(get("/quizzes/new")).andExpect(status().isForbidden());
        mvc.perform(post("/quizzes").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void studentCannotSeeStatistics() throws Exception {
        mvc.perform(get("/statistics")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "TEACHER")
    void teacherCannotTakeQuizOrSeeAttempts() throws Exception {
        mvc.perform(get("/quizzes/1/take")).andExpect(status().isForbidden());
        mvc.perform(get("/attempts")).andExpect(status().isForbidden());
    }

    @Test
    void teacherCanOpenQuizBuilder() throws Exception {
        User teacher = new User("Teacher Name", "t@quiz.kz", "x", Role.TEACHER);
        teacher.setId(1L);
        when(quizService.newForm()).thenReturn(new QuizForm());
        when(quizService.listCategories()).thenReturn(List.of());

        mvc.perform(get("/quizzes/new").with(user(new AppUserDetails(teacher))))
                .andExpect(status().isOk())
                .andExpect(view().name("quiz-form"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Teacher Name")));
    }
}
