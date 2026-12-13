package com.knowledge.app.model.dto.response.document;

import java.util.List;

/**
 * Kết quả "Gợi ý cho bạn".
 *
 * @param mode  personal = theo sở thích; mixed = sở thích + phổ biến (mới xem ít tài liệu);
 *              major = phổ biến trong ngành (chưa có lịch sử); popular = phổ biến chung
 * @param items danh sách gợi ý, đã xếp hạng
 */
public record Recommendations(String mode, List<Item> items) {

    /**
     * Một gợi ý.
     *
     * @param document        thẻ tài liệu
     * @param reason          lý do hiển thị, VD "Vì bạn đã xem: Ngôn ngữ truy vấn SQL"
     * @param becauseOfId     mã tài liệu trong lịch sử giống gợi ý nhất (null nếu gợi ý theo độ phổ biến)
     * @param becauseOfTitle  tên tài liệu đó
     * @param score           điểm (0–1)
     */
    public record Item(DocumentSummary document, String reason, Long becauseOfId, String becauseOfTitle,
            double score) {
    }
}
