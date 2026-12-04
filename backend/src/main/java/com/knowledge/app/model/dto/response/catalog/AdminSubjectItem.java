package com.knowledge.app.model.dto.response.catalog;

/** Một môn học kèm số tài liệu đang dùng. */
public record AdminSubjectItem(Long id, String name, String slug, long documents) {
}
