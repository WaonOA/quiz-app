package kz.iitu.quiz.dto.cardset;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** The whole set as the editor saves it: cards that are not listed are deleted. */
public record CardSetRequest(
        @NotBlank(message = "{validation.cardSet.title}")
        @Size(max = 150, message = "{validation.cardSet.tooLong}") String title,
        @Size(max = 500, message = "{validation.cardSet.tooLong}") String description,
        boolean shared,
        @NotNull(message = "{validation.cardSet.cards}")
        @Size(min = 1, max = 500, message = "{validation.cardSet.cards}") List<@Valid @NotNull CardRequest> cards) {

    /** {@code id} null = a new card; a known one keeps everyone's progress. */
    public record CardRequest(
            Long id,
            @NotBlank(message = "{validation.card.term}")
            @Size(max = 200, message = "{validation.cardSet.tooLong}") String term,
            @NotBlank(message = "{validation.card.definition}")
            @Size(max = 500, message = "{validation.cardSet.tooLong}") String definition) {
    }
}
