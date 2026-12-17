package com.knowledge.app.model.dto.response.admin;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Một đơn Pro trên trang "Đơn Pro" của admin (kèm người mua, mã giao dịch VNPAY, ngân hàng). */
public record AdminProOrderItem(
        Long id,
        Long userId,
        String username,
        String displayName,
        String plan,
        String label,
        BigDecimal amount,
        String status, // PENDING, PAID, FAILED, CANCELLED, GRANTED
        String txnRef,
        String vnpTransactionNo,
        String bankCode,
        LocalDateTime paidAt,
        LocalDateTime startsAt,
        LocalDateTime endsAt,
        LocalDateTime createdAt) {
}
