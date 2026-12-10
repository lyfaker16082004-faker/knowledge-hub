package com.knowledge.app.model.enums;

/**
 * Trạng thái một báo cáo vi phạm (Sprint 5 - US5.2).
 */
public enum ReportStatus {

    PENDING, // Chờ admin xử lý
    RESOLVED, // Đã xử lý (ẩn nội dung / khoá tài khoản)
    DISMISSED; // Bỏ qua (báo cáo không đúng)

    public boolean is(String value) {
        return name().equals(value);
    }
}
