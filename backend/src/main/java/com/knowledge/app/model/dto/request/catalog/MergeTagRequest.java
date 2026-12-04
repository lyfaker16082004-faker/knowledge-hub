package com.knowledge.app.model.dto.request.catalog;

import jakarta.validation.constraints.NotNull;

/** Gộp thẻ: mọi bài viết/tài liệu đang gắn thẻ nguồn chuyển sang thẻ đích, rồi xóa thẻ nguồn. */
public record MergeTagRequest(@NotNull Long targetId) {
}
