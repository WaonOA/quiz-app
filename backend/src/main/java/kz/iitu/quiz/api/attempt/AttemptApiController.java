package kz.iitu.quiz.api.attempt;

import jakarta.validation.Valid;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.MyAttemptsDto;
import kz.iitu.quiz.dto.QuizResultDto;
import kz.iitu.quiz.dto.StatsPeriod;
import kz.iitu.quiz.dto.SubmitResult;
import kz.iitu.quiz.service.AttemptService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Taking a quiz one question at a time; answers are checked only on the server. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AttemptApiController {

    private final AttemptService attemptService;

    @GetMapping("/quizzes/{quizId}/take")
    public TakeResponse take(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long quizId,
                             @RequestParam(name = "code", required = false) String code) {
        return TakeResponse.from(attemptService.take(quizId, me.getId(), code));
    }

    @PostMapping("/quizzes/{quizId}/take")
    public SubmitResult answer(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long quizId,
                               @Valid @RequestBody AnswerRequest request) {
        return attemptService.submitAnswer(quizId, request.attemptId(), me.getId(), request.questionId(),
                request.optionIds(), request.texts());
    }

    public record LeftPageResponse(int leftPageCount) {
    }

    /** The student left the page (another tab or app) during the attempt. */
    @PostMapping("/attempts/{id}/left")
    public LeftPageResponse leftPage(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return new LeftPageResponse(attemptService.leftPage(id, me.getId()));
    }

    @PostMapping("/attempts/{id}/exit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void exit(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        attemptService.exit(id, me.getId());
    }

    @GetMapping("/attempts/{id}")
    public QuizResultDto result(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return attemptService.getResult(id, me.getId());
    }

    @GetMapping("/attempts")
    public MyAttemptsDto myAttempts(@AuthenticationPrincipal AppUserDetails me,
                                    @RequestParam(name = "q", required = false) String query,
                                    @RequestParam(name = "period", defaultValue = "ALL") StatsPeriod period) {
        return attemptService.myAttempts(me.getId(), query, period);
    }
}
