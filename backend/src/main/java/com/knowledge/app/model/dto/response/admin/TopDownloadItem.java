package com.knowledge.app.model.dto.response.admin;

/** Một tài liệu trong bảng "tải nhiều nhất" (downloads = số lượt tải trong khoảng thời gian chọn). */
public record TopDownloadItem(Long id, String title, String category, String accessType, long downloads,
        long uniqueUsers) {
}
