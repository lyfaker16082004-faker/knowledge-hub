package com.knowledge.app.service.document;

import com.knowledge.app.common.response.PageResponse;
import com.knowledge.app.model.dto.response.document.DocumentSummary;

/**
 * Lượt xem tài liệu: ghi lại mỗi lần mở trang chi tiết và cho xem lại lịch sử.
 * Code xử lý nằm trong DocumentViewServiceImpl.
 */
public interface DocumentViewService {

    /**
     * Ghi một lượt xem. Không ghi (và không báo lỗi) khi:
     * tài liệu chưa công bố, người xem là tác giả, hoặc người này vừa xem tài liệu trong 30 phút.
     *
     * @param userId  người xem đã đăng nhập (null nếu là khách)
     * @param source  người xem vào trang từ đâu; giá trị lạ được đổi thành "direct"
     * @param visitor mã ngẫu nhiên trình duyệt của khách (bỏ qua nếu đã đăng nhập)
     * @return true nếu đã ghi một lượt mới
     */
    boolean record(Long documentId, Long userId, String source, String visitor);

    /** Tài liệu người dùng đã xem gần đây (mỗi tài liệu một lần, mới nhất lên đầu). */
    PageResponse<DocumentSummary> recent(Long userId, int page, int size);
}
