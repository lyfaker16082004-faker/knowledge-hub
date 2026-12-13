package com.knowledge.app.repository.custom;

import java.util.List;

import org.springframework.data.domain.Page;

import com.knowledge.app.model.entity.Document;

/**
 * Tìm kiếm tài liệu bằng SQL tự viết (không dùng được query method của Spring Data
 * vì điều kiện thay đổi theo bộ lọc).
 *
 * Code xử lý nằm trong repository/impl/DocumentSearchRepositoryImpl.
 */
public interface DocumentSearchRepository {

    /**
     * @param keyword       từ khoá (chuỗi rỗng = không lọc)
     * @param accessType    FREE, PRO hoặc chuỗi rỗng
     * @param tag           tên nhãn (null hoặc rỗng = không lọc)
     * @param order         newest, title, featured hoặc popular
     * @param categoryId    các tham số kiểu Long: null = không lọc
     */
    Page<Document> search(String keyword, Long categoryId, String accessType, Long institutionId,
            Long majorId, Long subjectId, String tag, String order, int page, int size);

    /**
     * Tài liệu liên quan đến một tài liệu (đã công bố, không gồm chính nó), xếp theo điểm giống nhau:
     * cùng môn học +5, cùng chủ đề +3, mỗi nhãn chung +2, cùng ngành +1.
     * Chỉ lấy tài liệu có điểm > 0; cùng điểm thì nhiều lượt tải hơn, mới hơn lên trước.
     */
    List<Document> related(Long documentId, int limit);
}
