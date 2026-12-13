package com.knowledge.app.model.dto.request.document;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Ghi một lượt xem tài liệu.
 *
 * @param source  người xem vào trang từ đâu (related, recommend, library, search, home, bookmarks, history, profile, direct)
 * @param visitor mã ngẫu nhiên trình duyệt tự tạo cho khách chưa đăng nhập (để không đếm trùng)
 */
public record RecordViewRequest(
        @Size(max = 20) String source,
        @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9-]*") String visitor) {
}
