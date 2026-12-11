package kz.iitu.quiz.api.quiz;

import kz.iitu.quiz.entity.Category;

/** {@code code} (may be null) is translated by the client as {@code category.<code>}; otherwise show {@code name}. */
public record CategoryDto(Long id, String code, String name) {

    public static CategoryDto from(Category category) {
        return new CategoryDto(category.getId(), category.getCode(), category.getName());
    }
}
