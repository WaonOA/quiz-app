package kz.iitu.quiz.api.review;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.ReviewDto;
import kz.iitu.quiz.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Repetition of the questions the student got wrong. */
@RestController
@RequestMapping("/api/v1/review")
@RequiredArgsConstructor
public class ReviewApiController {

    /** Like an answer in a quiz; both lists empty = "I don't know". */
    public record ReviewAnswer(@NotNull Long questionId, List<Long> optionIds, List<String> texts) {
    }

    private final ReviewService reviewService;

    @GetMapping
    public ReviewDto next(@AuthenticationPrincipal AppUserDetails me) {
        return reviewService.next(me.getId());
    }

    @PostMapping
    public ReviewDto.Result answer(@AuthenticationPrincipal AppUserDetails me, @Valid @RequestBody ReviewAnswer answer) {
        return reviewService.answer(me.getId(), answer.questionId(), answer.optionIds(), answer.texts());
    }
}
