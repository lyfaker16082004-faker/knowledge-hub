package com.knowledge.app.model.dto.response.catalog;

/** Một môn học kèm chủ đề chứa nó và số tài liệu đang dùng. */
public record AdminSubjectItem(Long id, String name, String slug, Long categoryId, String categoryName,
        long documents) {
}
