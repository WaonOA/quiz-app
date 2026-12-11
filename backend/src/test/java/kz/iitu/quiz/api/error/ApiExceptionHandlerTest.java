package kz.iitu.quiz.api.error;

import jakarta.validation.Valid;
import kz.iitu.quiz.dto.RegisterForm;
import kz.iitu.quiz.exception.FormValidationException;
import kz.iitu.quiz.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = ApiExceptionHandlerTest.ThrowingController.class)
@Import({ApiExceptionHandler.class, ApiExceptionHandlerTest.ThrowingController.class,
        kz.iitu.quiz.config.I18nConfig.class, kz.iitu.quiz.i18n.I18nHelper.class,
        kz.iitu.quiz.i18n.Plural.class, kz.iitu.quiz.i18n.Messages.class})
@WithMockUser
class ApiExceptionHandlerTest {

    @RestController
    @RequestMapping("/api/v1/test")
    static class ThrowingController {

        @GetMapping("/not-found")
        void notFound() {
            throw new NotFoundException("error.quiz.notFound");
        }

        @GetMapping("/form")
        void form() {
            throw new FormValidationException("email", "validation.email.taken");
        }

        @PostMapping("/register")
        void register(@Valid @RequestBody RegisterForm form) {
        }

        @GetMapping("/boom")
        void boom() {
            throw new RuntimeException("secret");
        }
    }

    @Autowired MockMvc mvc;

    @Test
    void notFoundReturns404WithCode() throws Exception {
        mvc.perform(get("/api/v1/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("error.quiz.notFound"));
    }

    @Test
    void formValidationReturnsFieldErrors() throws Exception {
        mvc.perform(get("/api/v1/test/form"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation.form.fixFields"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"))
                .andExpect(jsonPath("$.fieldErrors[0].code").value("validation.email.taken"));
    }

    @Test
    void beanValidationReturnsRawKey() throws Exception {
        mvc.perform(post("/api/v1/test/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation.form.fixFields"))
                .andExpect(jsonPath("$.fieldErrors[*].code", hasItem("validation.email.required")))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("email")));
    }

    @Test
    void unexpectedErrorHidesDetails() throws Exception {
        mvc.perform(get("/api/v1/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("error.generic.text"))
                .andExpect(content().string(not(containsString("secret"))));
    }
}
