package com.knowledge.app.model.dto.request.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Thêm/sửa môn học: tên và chủ đề chứa môn đó. */
public record SubjectRequest(
        @NotBlank(message = "Tên môn học không được để trống") @Size(max = 150) String name,
        @NotNull(message = "Hãy chọn chủ đề cho môn học") @Positive Long categoryId) {
}
