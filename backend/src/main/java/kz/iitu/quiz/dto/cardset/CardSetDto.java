package kz.iitu.quiz.dto.cardset;

import java.util.List;

/** @param cards null in the list of sets */
public record CardSetDto(Long id, String title, String description, Long ownerId, String ownerName, boolean mine, boolean shared,
                         int cardCount, int learnedCount, List<CardDto> cards) {

    public record CardDto(Long id, String term, String definition, boolean learned) {
    }
}
