package kz.iitu.quiz.controller;

import jakarta.validation.Valid;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.QuizForm;
import kz.iitu.quiz.entity.QuestionType;
import kz.iitu.quiz.exception.FormValidationException;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.i18n.Messages;
import kz.iitu.quiz.service.QuizService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
@RequestMapping("/quizzes")
@RequiredArgsConstructor
public class QuizController {

    private final QuizService quizService;
    private final Messages messages;

    /**
     * The builder posts to /quizzes and /quizzes/{id}. If a page rendered from such a POST (a form with errors)
     * is reloaded with GET, e.g. by the language switcher, open the matching builder page instead of a 404.
     */
    @GetMapping
    public String createPageAlias() {
        return "redirect:/quizzes/new";
    }

    @GetMapping("/{id}")
    public String editPageAlias(@PathVariable Long id) {
        return "redirect:/quizzes/" + id + "/edit";
    }

    @GetMapping("/new")
    public String newQuiz(@RequestParam(name = "uploadError", required = false) String uploadError, Model model) {
        addUploadError(uploadError, model);
        model.addAttribute("quizForm", quizService.newForm());
        return formView(model, null);
    }

    @PostMapping
    public String create(@AuthenticationPrincipal AppUserDetails me,
                         @Valid @ModelAttribute("quizForm") QuizForm form, BindingResult result,
                         @RequestParam(name = "action", defaultValue = "save") String action,
                         Model model, RedirectAttributes redirect) {
        return save(me, null, form, result, action, model, redirect);
    }

    @GetMapping("/{id}/edit")
    public String edit(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
                       @RequestParam(name = "uploadError", required = false) String uploadError, Model model) {
        addUploadError(uploadError, model);
        model.addAttribute("quizForm", quizService.editForm(id, me.getId()));
        model.addAttribute("quiz", quizService.getAuthorSummary(id, me.getId()));
        return formView(model, id);
    }

    @PostMapping("/{id}")
    public String update(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
                         @Valid @ModelAttribute("quizForm") QuizForm form, BindingResult result,
                         @RequestParam(name = "action", defaultValue = "save") String action,
                         Model model, RedirectAttributes redirect) {
        model.addAttribute("quiz", quizService.getAuthorSummary(id, me.getId()));
        return save(me, id, form, result, action, model, redirect);
    }

    @PostMapping("/join")
    public String join(@RequestParam("code") String code, RedirectAttributes redirect) {
        try {
            Long quizId = quizService.findPublishedIdByJoinCode(code);
            return "redirect:" + UriComponentsBuilder.fromPath("/quizzes/{id}/take")
                    .queryParam("code", code.trim()).buildAndExpand(quizId).toUriString();
        } catch (NotFoundException e) {
            redirect.addFlashAttribute("joinError", messages.get(e));
            return "redirect:/dashboard";
        }
    }

    private String save(AppUserDetails me, Long id, QuizForm form, BindingResult result, String action,
                        Model model, RedirectAttributes redirect) {
        boolean publish = "publish".equals(action);
        if (result.hasErrors()) {
            result.reject("validation.form.fixFields");
            return formView(model, id);
        }
        Long savedId;
        try {
            savedId = quizService.saveQuiz(id, form, me.getId(), publish);
        } catch (FormValidationException e) {
            for (FormValidationException.FieldMessage error : e.getErrors()) {
                if (error.field() != null) {
                    result.rejectValue(error.field(), error.code(), error.args(), error.code());
                } else {
                    result.reject(error.code(), error.args(), error.code());
                }
            }
            return formView(model, id);
        }
        redirect.addFlashAttribute("success", messages.get(publish ? "quiz.builder.published" : "quiz.builder.saved"));
        return "redirect:/quizzes/" + savedId + "/edit";
    }

    private void addUploadError(String uploadError, Model model) {
        if (uploadError != null) {
            model.addAttribute("uploadError", messages.get("quiz.builder.uploadTooLarge", 5));
        }
    }

    private String formView(Model model, Long id) {
        model.addAttribute("categories", quizService.listCategories());
        model.addAttribute("questionTypes", QuestionType.values());
        model.addAttribute("quizId", id);
        return "quiz-form";
    }
}
