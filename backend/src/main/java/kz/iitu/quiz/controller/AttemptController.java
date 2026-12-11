package kz.iitu.quiz.controller;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.StatsPeriod;
import kz.iitu.quiz.dto.SubmitResult;
import kz.iitu.quiz.dto.TakeState;
import kz.iitu.quiz.service.AttemptService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
@RequiredArgsConstructor
public class AttemptController {

    private final AttemptService attemptService;

    @GetMapping("/quizzes/{quizId}/take")
    public String take(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long quizId,
                       @RequestParam(name = "code", required = false) String code, Model model) {
        TakeState state = attemptService.take(quizId, me.getId(), code);
        if (state.isFinished()) {
            return "redirect:/attempts/" + state.finishedAttemptId();
        }
        model.addAttribute("q", state.question());
        return "quiz-take";
    }

    @PostMapping("/quizzes/{quizId}/take")
    public String answer(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long quizId,
                         @RequestParam Long attemptId, @RequestParam Long questionId,
                         @RequestParam(name = "optionId", required = false) List<Long> optionIds) {
        SubmitResult result = attemptService.submitAnswer(quizId, attemptId, me.getId(), questionId, optionIds);
        return result.finished()
                ? "redirect:/attempts/" + result.attemptId()
                : "redirect:/quizzes/" + quizId + "/take";
    }

    @PostMapping("/attempts/{id}/exit")
    public String exit(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        attemptService.exit(id, me.getId());
        return "redirect:/dashboard";
    }

    @GetMapping("/attempts/{id}")
    public String result(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id, Model model) {
        model.addAttribute("result", attemptService.getResult(id, me.getId()));
        return "quiz-result";
    }

    @GetMapping("/attempts")
    public String myAttempts(@AuthenticationPrincipal AppUserDetails me,
                             @RequestParam(name = "q", required = false) String query,
                             @RequestParam(name = "period", defaultValue = "ALL") StatsPeriod period,
                             Model model) {
        model.addAttribute("data", attemptService.myAttempts(me.getId(), query, period));
        model.addAttribute("q", query);
        model.addAttribute("period", period);
        model.addAttribute("periods", StatsPeriod.values());
        return "my-attempts";
    }
}
