package com.knowledge.app.model.dto.response.admin;

import java.math.BigDecimal;

/**
 * Số liệu Pro và doanh thu cho admin.
 * Doanh thu = tổng tiền các đơn đã thanh toán (PAID và CANCELLED, vì CANCELLED là đã trả tiền rồi mới hủy).
 */
public record ProStats(
        long proUsers,
        BigDecimal revenueTotal,
        BigDecimal revenueThisMonth,
        long succeeded, // đơn VNPAY thanh toán thành công (PAID + CANCELLED, không tính đơn admin cấp)
        long paid,
        long failed,
        long pending,
        long cancelled,
        long granted) {
}
