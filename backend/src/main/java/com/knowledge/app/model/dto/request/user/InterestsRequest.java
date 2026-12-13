package com.knowledge.app.model.dto.request.user;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Lưu chủ đề quan tâm. Danh sách rỗng = bỏ hết lựa chọn.
 */
public record InterestsRequest(@NotNull @Size(max = 20) List<@NotNull @Positive Long> categoryIds) {
}
