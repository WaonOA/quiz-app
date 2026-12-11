package kz.iitu.quiz.controller;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.service.QuizService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequiredArgsConstructor
public class DashboardController {

    private final QuizService quizService;

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal AppUserDetails me,
                            @RequestParam(name = "category", required = false) Long categoryId,
                            Model model) {
        model.addAttribute("categories", quizService.listCategories());
        model.addAttribute("selectedCategory", categoryId);
        model.addAttribute("quizzes", quizService.catalog(categoryId));
        if (me != null && me.isTeacher()) {
            model.addAttribute("myQuizzes", quizService.quizzesByAuthor(me.getId()));
        }
        return "dashboard";
    }
}
