package com.knowledge.app.model.dto.request.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Thêm/sửa môn học: chỉ có tên. */
public record NameRequest(@NotBlank(message = "Tên không được để trống") @Size(max = 150) String name) {
}
