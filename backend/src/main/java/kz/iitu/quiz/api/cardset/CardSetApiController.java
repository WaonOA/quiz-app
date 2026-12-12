package kz.iitu.quiz.api.cardset;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.cardset.CardSetDto;
import kz.iitu.quiz.dto.cardset.CardSetPage;
import kz.iitu.quiz.dto.cardset.CardSetRequest;
import kz.iitu.quiz.dto.cardset.LearnDto;
import kz.iitu.quiz.service.CardSetService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Study cards of teachers and students. Ownership and sharing are checked in the service. */
@RestController
@RequestMapping("/api/v1/card-sets")
@RequiredArgsConstructor
public class CardSetApiController {

    public record IdResponse(Long id) {
    }

    /** {@code answer} blank = "I don't know". */
    public record LearnAnswer(@NotNull Long cardId, String answer) {
    }

    private final CardSetService cardSetService;

    @GetMapping
    public List<CardSetDto> list(@AuthenticationPrincipal AppUserDetails me) {
        return cardSetService.list(me.getId());
    }

    @GetMapping("/catalog")
    public CardSetPage catalog(@AuthenticationPrincipal AppUserDetails me,
                               @RequestParam(name = "q", required = false) String query,
                               @RequestParam(name = "page", defaultValue = "0") int page,
                               @RequestParam(name = "size", defaultValue = "12") int size) {
        return cardSetService.catalog(query, page, size, me.getId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IdResponse create(@AuthenticationPrincipal AppUserDetails me, @Valid @RequestBody CardSetRequest request) {
        return new IdResponse(cardSetService.create(request, me.getId()));
    }

    @GetMapping("/{id}")
    public CardSetDto get(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return cardSetService.get(id, me.getId());
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
                       @Valid @RequestBody CardSetRequest request) {
        cardSetService.update(id, request, me.getId());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        cardSetService.delete(id, me.getId());
    }

    @GetMapping("/{id}/learn")
    public LearnDto learn(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return cardSetService.learn(id, me.getId());
    }

    @PostMapping("/{id}/learn")
    public LearnDto.Result answer(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
                                  @Valid @RequestBody LearnAnswer answer) {
        return cardSetService.answer(id, answer.cardId(), answer.answer(), me.getId());
    }

    /** Forgets the user's progress in the set. */
    @DeleteMapping("/{id}/learn")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restart(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        cardSetService.restart(id, me.getId());
    }
}
