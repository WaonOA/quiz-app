package kz.iitu.quiz.api.quiz;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.BankQuestionDto;
import kz.iitu.quiz.service.QuizService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Questions a teacher can reuse in the builder, with their answers. */
@RestController
@RequiredArgsConstructor
public class QuestionBankApiController {

    private final QuizService quizService;

    @GetMapping("/api/v1/questions")
    public List<BankQuestionDto> bank(@AuthenticationPrincipal AppUserDetails me,
                                      @RequestParam(name = "q", required = false) String query,
                                      @RequestParam(name = "own", defaultValue = "false") boolean own) {
        return quizService.questionBank(me.getId(), query, own);
    }
}
