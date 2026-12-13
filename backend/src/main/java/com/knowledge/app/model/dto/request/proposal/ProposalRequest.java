package com.knowledge.app.model.dto.request.proposal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Người dùng đề xuất thêm trường / ngành / môn học còn thiếu.
 * province: chỉ dùng cho trường (không bắt buộc). categoryId: bắt buộc với môn học.
 */
public record ProposalRequest(
        @NotBlank(message = "Hãy nhập tên") @Size(min = 3, max = 150, message = "Tên cần từ 3 đến 150 ký tự") String name,
        @Size(max = 100) String province,
        @Positive Long categoryId) {
}
