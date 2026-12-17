package com.knowledge.app.model.dto.request.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Admin thêm thẻ mới. */
public record TagRequest(@NotBlank(message = "Tên thẻ không được để trống") @Size(max = 80) String name) {
}
