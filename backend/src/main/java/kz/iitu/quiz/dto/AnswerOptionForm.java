package kz.iitu.quiz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnswerOptionForm {

    private Long id;

    @NotBlank(message = "{validation.answerText.required}")
    @Size(max = 500, message = "{validation.answerText.tooLong}")
    private String text;

    /** The counterpart of a MATCHING pair. */
    @Size(max = 500, message = "{validation.answerText.tooLong}")
    private String matchText;

    /** Used by MULTIPLE_CHOICE questions (checkboxes). Single choice / true-false use {@code correctIndex}. */
    private boolean correct;

    public AnswerOptionForm(Long id, String text) {
        this(id, text, null, false);
    }
}
