package com.knowledge.app.model.enums;

/**
 * Loại truy cập của tài liệu.
 *
 * Database vẫn lưu dạng chuỗi (VD: "FREE"). Dùng enum để không gõ sai chuỗi trong code.
 */
public enum AccessType {

    FREE, // Miễn phí: ai đăng nhập cũng tải được
    PRO; // Chỉ tài khoản Pro (còn hạn) mới tải được

    /** So sánh với giá trị chuỗi lấy từ database. VD: AccessType.FREE.is(entity.getStatus()) */
    public boolean is(String value) {
        return name().equals(value);
    }
}
