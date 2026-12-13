package com.knowledge.app.service.document;

import java.util.List;

import com.knowledge.app.model.dto.response.document.Interests;
import com.knowledge.app.model.dto.response.document.Recommendations;

/**
 * Mục "Gợi ý cho bạn": gợi ý tài liệu theo lịch sử xem / tải / lưu của người dùng (lọc theo nội dung, TF-IDF).
 * Mục "Tài liệu liên quan" ở trang chi tiết không dùng service này (dùng câu SQL trong DocumentSearchRepository).
 */
public interface RecommendationService {

    Recommendations forUser(Long userId, int size);

    /** Chủ đề quan tâm đã chọn (dùng khi người dùng chưa có lịch sử). */
    Interests interests(Long userId);

    /** Thay toàn bộ chủ đề quan tâm. Chỉ nhận chủ đề đang bật. */
    Interests saveInterests(Long userId, List<Long> categoryIds);
}
