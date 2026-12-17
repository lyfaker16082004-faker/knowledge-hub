package com.knowledge.app.model.dto.request.proposal;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Admin xử lý một đề xuất.
 * - Duyệt: name (không bắt buộc) để sửa lại tên cho chuẩn trước khi duyệt.
 * - Gộp: targetId là mục đã có mà đề xuất bị trùng.
 */
public record ProposalDecisionRequest(@Size(max = 150) String name, @Positive Long targetId) {
}
