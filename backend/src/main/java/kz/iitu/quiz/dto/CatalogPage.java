package kz.iitu.quiz.dto;

import java.util.List;

/** One page of the quiz catalog; {@code page} counts from 0. */
public record CatalogPage(List<QuizCardDto> items, int page, int size, long totalItems, int totalPages) {
}
