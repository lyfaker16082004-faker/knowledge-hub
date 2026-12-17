package com.knowledge.app.model.dto.response.document;

import java.util.List;

/**
 * Chủ đề quan tâm của người dùng.
 *
 * @param categoryIds mã các chủ đề đã chọn
 * @param hasHistory  đã xem / tải / lưu tài liệu nào chưa (chưa có thì trang chủ mời chọn chủ đề)
 */
public record Interests(List<Long> categoryIds, boolean hasHistory) {
}
