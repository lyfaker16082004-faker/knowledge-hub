package com.knowledge.app.model.dto.request.pro;

import jakarta.validation.constraints.*;

/** Gói Pro người dùng chọn mua: MONTHLY hoặc YEARLY. */
public record BuyProRequest(@NotBlank @Pattern(regexp = "MONTHLY|YEARLY") String plan) {
}
