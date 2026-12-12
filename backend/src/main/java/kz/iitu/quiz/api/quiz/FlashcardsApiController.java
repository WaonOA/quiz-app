package kz.iitu.quiz.api.quiz;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.FlashcardsDto;
import kz.iitu.quiz.service.AttemptService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Studying a quiz with flashcards. */
@RestController
@RequiredArgsConstructor
public class FlashcardsApiController {

    private final AttemptService attemptService;

    @GetMapping("/api/v1/quizzes/{id}/cards")
    public FlashcardsDto cards(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return attemptService.flashcards(id, me.getId());
    }
}
