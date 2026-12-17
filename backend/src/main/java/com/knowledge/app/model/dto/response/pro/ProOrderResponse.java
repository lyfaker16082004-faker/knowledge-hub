package com.knowledge.app.model.dto.response.pro;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Một đơn mua Pro trong lịch sử. */
public record ProOrderResponse(Long id, String plan, String label, BigDecimal amount,
        String status, // PENDING, PAID, FAILED, CANCELLED, GRANTED
        LocalDateTime paidAt, LocalDateTime startsAt, LocalDateTime endsAt, LocalDateTime createdAt) {
}
