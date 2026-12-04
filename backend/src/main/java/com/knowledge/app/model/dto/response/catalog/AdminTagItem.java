package com.knowledge.app.model.dto.response.catalog;

/** Một thẻ kèm số bài viết và tài liệu đang gắn (total = posts + documents). */
public record AdminTagItem(Long id, String name, String slug, long posts, long documents, long total) {
}
