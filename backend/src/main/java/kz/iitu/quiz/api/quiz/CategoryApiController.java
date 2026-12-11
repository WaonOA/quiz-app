package kz.iitu.quiz.api.quiz;

import kz.iitu.quiz.service.QuizService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class CategoryApiController {

    private final QuizService quizService;

    @GetMapping("/api/v1/categories")
    public List<CategoryDto> categories() {
        return quizService.listCategories().stream().map(CategoryDto::from).toList();
    }
}
