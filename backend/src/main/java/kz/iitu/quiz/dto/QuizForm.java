package kz.iitu.quiz.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class QuizForm {

    @NotBlank(message = "{validation.title.required}")
    @Size(max = 150, message = "{validation.title.tooLong}")
    private String title;

    @Size(max = 1000, message = "{validation.description.tooLong}")
    private String description;

    @NotNull(message = "{validation.category.required}")
    private Long categoryId;

    private boolean publicQuiz = true;

    /** Each attempt gets its own order of questions and answers. */
    private boolean shuffleQuestions;

    /** Students may open the questions with their answers as flashcards. */
    private boolean flashcards;

    /** Attempts one student may start; empty means no limit. */
    @Min(value = 1, message = "{validation.maxAttempts.range}")
    @Max(value = 100, message = "{validation.maxAttempts.range}")
    private Integer maxAttempts;

    @Valid
    private List<QuestionForm> questions = new ArrayList<>();
}
