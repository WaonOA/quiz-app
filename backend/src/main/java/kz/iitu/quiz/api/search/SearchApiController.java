package kz.iitu.quiz.api.search;

import kz.iitu.quiz.dto.SearchResultDto;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.service.SearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/search")
@RequiredArgsConstructor
public class SearchApiController {

    private final SearchService searchService;

    /** Quizzes, card sets and classes the user may open whose name contains {@code q} (two letters or more). */
    @GetMapping
    public SearchResultDto search(@AuthenticationPrincipal AppUserDetails me,
                                  @RequestParam(name = "q", defaultValue = "") String query) {
        return searchService.search(query, me.getId(), me.getRole());
    }
}
