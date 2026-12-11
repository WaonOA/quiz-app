package kz.iitu.quiz.dto;

import jakarta.validation.Valid;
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

    @Valid
    private List<QuestionForm> questions = new ArrayList<>();
}
