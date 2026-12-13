package com.knowledge.app.model.dto.request.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Thêm/sửa chủ đề. active null = giữ nguyên (khi thêm mới thì mặc định hiện). */
public record CategoryRequest(
        @NotBlank(message = "Tên chủ đề không được để trống") @Size(max = 100) String name,
        @Size(max = 500) String description,
        Boolean active) {
}
