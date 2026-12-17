package com.knowledge.app.model.dto.response.document;

import java.util.List;

/**
 * Kết quả "Tóm tắt ý chính" trả về khi người dùng bấm nút ở trang chi tiết tài liệu.
 * Tóm tắt ngay lúc bấm, không lưu vào database (file đổi thì lần bấm sau tự ra bản mới).
 * Mọi câu lấy nguyên văn trong tài liệu (TextRank), không có câu tự viết.
 *
 * @param status   DONE (có bản tóm tắt) hoặc SKIPPED (không tóm tắt được tài liệu này)
 * @param overview Tổng quan: 3 câu ý chính của cả tài liệu (rỗng nếu SKIPPED)
 * @param sections Nội dung từng phần (tài liệu từ 1.000 từ): mỗi phần lớn 1-2 câu tiêu biểu
 * @param reason   lý do khi SKIPPED (vd "dưới 200 từ")
 * @param method   cách tóm tắt (vd textrank-sections-v2)
 * @param seconds  thời gian tóm tắt bên dịch vụ Python
 */
public record SummaryResult(
        String status,
        List<String> overview,
        List<Section> sections,
        String reason,
        String method,
        Double seconds) {

    /** Một phần của tài liệu. title = tên mục (null nếu tài liệu không có mục rõ ràng). */
    public record Section(String title, List<String> sentences) {
    }
}
