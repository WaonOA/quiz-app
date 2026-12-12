package kz.iitu.quiz.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import kz.iitu.quiz.entity.QuestionType;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

@Data
public class QuestionForm {

    public static final int MIN_OPTIONS = 2;
    public static final int MAX_OPTIONS = 6;
    public static final int DEFAULT_OPTIONS = 4;
    public static final List<String> TRUE_FALSE_TEXTS = List.of("True", "False");
    public static final int MIN_TIME = 10;
    public static final int MAX_TIME = 300;

    private Long id;

    @NotNull(message = "{validation.questionType.required}")
    private QuestionType type = QuestionType.SINGLE_CHOICE;

    @NotBlank(message = "{validation.questionText.required}")
    @Size(max = 1000, message = "{validation.questionText.tooLong}")
    private String text;

    /** Optional; students see it in the review after the attempt. The text of a slide, shown at once. */
    @Size(max = 1000, message = "{validation.explanation.tooLong}")
    private String explanation;

    @NotNull(message = "{validation.timeLimit.required}")
    @Min(value = MIN_TIME, message = "{validation.timeLimit.min}")
    @Max(value = MAX_TIME, message = "{validation.timeLimit.max}")
    private Integer timeLimitSeconds = 30;

    /** Index of the correct option for SINGLE_CHOICE and TRUE_FALSE (radio group → exactly one). */
    private Integer correctIndex;

    @Valid
    /** The minimum depends on the type and is checked by QuizService. */
    @Size(max = MAX_OPTIONS, message = "{validation.options.size}")
    private List<AnswerOptionForm> options = new ArrayList<>();

    /** Newly uploaded picture (optional). The API sends it as a separate multipart part, never in JSON. */
    @JsonIgnore
    private MultipartFile image;

    /** Current picture, only echoed back to re-render the form; the server trusts the database value. */
    private String imageUrl;

    private boolean removeImage;

    /** For a question taken from the bank: the question whose picture is copied. */
    private Long sourceId;

    public boolean isMultiple() {
        return type == QuestionType.MULTIPLE_CHOICE;
    }

    public boolean isTrueFalse() {
        return type == QuestionType.TRUE_FALSE;
    }

    /** How many options a question of this type needs at least. */
    public static int minOptions(QuestionType type) {
        return type == QuestionType.OPEN || type == QuestionType.SLIDE ? 0 : type == QuestionType.FILL_BLANK ? 1 : MIN_OPTIONS;
    }

    public static QuestionForm empty() {
        QuestionForm form = new QuestionForm();
        for (int i = 0; i < DEFAULT_OPTIONS; i++) {
            form.getOptions().add(new AnswerOptionForm());
        }
        return form;
    }
}
