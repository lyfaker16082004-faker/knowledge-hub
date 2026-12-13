package com.knowledge.app.model.dto.response.admin;

/** Một tài liệu trong bảng "xem nhiều nhất" (views = số lượt xem trong khoảng thời gian chọn). */
public record TopViewItem(Long id, String title, String category, String accessType, long views,
        long uniqueViewers) {
}
