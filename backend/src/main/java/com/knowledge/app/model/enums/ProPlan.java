package com.knowledge.app.model.enums;

import java.math.BigDecimal;

/**
 * Các gói Pro. Muốn đổi giá hoặc thêm gói thì sửa ngay tại đây.
 */
public enum ProPlan {

    MONTHLY("Pro 1 tháng", 1, new BigDecimal("29000")),
    YEARLY("Pro 1 năm", 12, new BigDecimal("290000"));

    private final String label;
    private final int months;
    private final BigDecimal price; // VNĐ

    ProPlan(String label, int months, BigDecimal price) {
        this.label = label;
        this.months = months;
        this.price = price;
    }

    public String getLabel() {
        return label;
    }

    public int getMonths() {
        return months;
    }

    public BigDecimal getPrice() {
        return price;
    }
}
