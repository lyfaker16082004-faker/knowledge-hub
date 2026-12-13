package com.knowledge.app.model.dto.response.catalog;

/** Một chủ đề trên trang Danh mục của admin, kèm số môn học, tài liệu và bài viết đang dùng. */
public record AdminCategoryItem(Long id, String name, String slug, String description, int sortOrder,
        boolean active, long subjects, long documents, long posts) {
}
