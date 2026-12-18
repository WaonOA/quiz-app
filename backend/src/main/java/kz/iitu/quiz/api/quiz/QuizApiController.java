package kz.iitu.quiz.api.quiz;

import jakarta.validation.Valid;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.CatalogPage;
import kz.iitu.quiz.dto.PopularQuizDto;
import kz.iitu.quiz.dto.QuestionForm;
import kz.iitu.quiz.dto.QuizCardDto;
import kz.iitu.quiz.dto.QuizForm;
import kz.iitu.quiz.service.QuizService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Catalog, quiz builder and join-by-code. A quiz is saved with one multipart request: part {@code quiz}
 * (JSON {@link QuizForm}) plus optional files {@code image-<question index>}, so a save stays atomic.
 */
@RestController
@RequestMapping("/api/v1/quizzes")
@RequiredArgsConstructor
public class QuizApiController {

    private static final Pattern IMAGE_PART = Pattern.compile("^image-(\\d+)$");

    private final QuizService quizService;

    @GetMapping
    public CatalogPage catalog(@RequestParam(name = "categoryId", required = false) Long categoryId,
                               @RequestParam(name = "q", required = false) String query,
                               @RequestParam(name = "page", defaultValue = "0") int page,
                               @RequestParam(name = "size", defaultValue = "12") int size) {
        return quizService.catalog(categoryId, query, page, size);
    }

    @GetMapping("/popular")
    public List<PopularQuizDto> popular(@RequestParam(name = "limit", defaultValue = "10") int limit) {
        return quizService.popular(limit);
    }

    @GetMapping("/mine")
    public List<QuizCardDto> mine(@AuthenticationPrincipal AppUserDetails me) {
        return quizService.quizzesByAuthor(me.getId());
    }

    @GetMapping("/new-form")
    public QuizForm newForm() {
        return quizService.newForm();
    }

    @GetMapping("/{id}/edit")
    public QuizEditResponse edit(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        QuizCardDto summary = quizService.getAuthorSummary(id, me.getId());
        return new QuizEditResponse(summary, quizService.editForm(id, me.getId()));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public QuizSavedResponse create(@AuthenticationPrincipal AppUserDetails me,
                                    @Valid @RequestPart("quiz") QuizForm form,
                                    @RequestParam(name = "publish", defaultValue = "false") boolean publish,
                                    MultipartHttpServletRequest request) {
        return save(me, null, form, publish, request);
    }

    @PutMapping(path = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public QuizSavedResponse update(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
                                    @Valid @RequestPart("quiz") QuizForm form,
                                    @RequestParam(name = "publish", defaultValue = "false") boolean publish,
                                    MultipartHttpServletRequest request) {
        quizService.getAuthorSummary(id, me.getId()); // 404 / 403 before validating the content
        return save(me, id, form, publish, request);
    }

    /** A copy of the author's quiz as a new draft with a new join code. */
    @PostMapping("/{id}/copy")
    public QuizSavedResponse copy(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        Long copyId = quizService.copyQuiz(id, me.getId());
        QuizCardDto copy = quizService.getAuthorSummary(copyId, me.getId());
        return new QuizSavedResponse(copy.id(), copy.joinCode(), copy.status());
    }

    /** Deletes the author's quiz; 409 when students already have results for it. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        quizService.deleteQuiz(id, me.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/join")
    public JoinResponse join(@RequestBody JoinRequest request) {
        return new JoinResponse(quizService.findPublishedIdByJoinCode(request.code()));
    }

    private QuizSavedResponse save(AppUserDetails me, Long id, QuizForm form, boolean publish,
                                   MultipartHttpServletRequest request) {
        attachImages(form, request.getFileMap());
        Long savedId = quizService.saveQuiz(id, form, me.getId(), publish);
        QuizCardDto saved = quizService.getAuthorSummary(savedId, me.getId());
        return new QuizSavedResponse(saved.id(), saved.joinCode(), saved.status());
    }

    /** Puts file {@code image-i} into question i, where QuizService expects uploads (same as the page form). */
    private static void attachImages(QuizForm form, Map<String, MultipartFile> files) {
        List<QuestionForm> questions = form.getQuestions();
        files.forEach((name, file) -> {
            Matcher m = IMAGE_PART.matcher(name);
            if (m.matches()) {
                int index = Integer.parseInt(m.group(1));
                if (index < questions.size()) {
                    questions.get(index).setImage(file);
                }
            }
        });
    }
}
