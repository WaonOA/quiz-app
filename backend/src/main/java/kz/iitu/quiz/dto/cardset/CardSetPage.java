package kz.iitu.quiz.dto.cardset;

import java.util.List;

/** One page of the catalog of public card sets; {@code page} counts from 0. */
public record CardSetPage(List<CardSetDto> items, int page, int size, long totalItems, int totalPages) {
}
