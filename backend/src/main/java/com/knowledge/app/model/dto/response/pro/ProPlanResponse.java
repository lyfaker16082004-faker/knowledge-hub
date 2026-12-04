package com.knowledge.app.model.dto.response.pro;

import java.math.BigDecimal;

/** Thông tin một gói Pro để hiện trên bảng giá. */
public record ProPlanResponse(String code, String label, int months, BigDecimal price) {
}
