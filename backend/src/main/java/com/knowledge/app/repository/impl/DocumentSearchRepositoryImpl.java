package com.knowledge.app.repository.impl;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.knowledge.app.model.entity.Document;
import com.knowledge.app.common.util.TextUtils;
import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.repository.DocumentRepository;
import com.knowledge.app.repository.custom.DocumentSearchRepository;

/**
 * Tìm kiếm tài liệu bằng SQL thuần (JdbcTemplate).
 *
 * Cách làm:
 * 1. Ghép câu SQL theo các bộ lọc người dùng chọn
 * 2. Đếm tổng số kết quả
 * 3. Lấy danh sách ID của trang hiện tại
 * 4. Dùng JPA tải đầy đủ Document theo các ID đó (giữ đúng thứ tự)
 *
 * Từ khóa: tách theo dấu phẩy thành các cụm; mỗi cụm khớp khi đủ mọi từ (xem TextUtils.wordsCondition).
 */
@Repository
public class DocumentSearchRepositoryImpl implements DocumentSearchRepository {

    private static final String TAG_LIKE_CONDITION = "EXISTS (SELECT 1 FROM document_tags dt JOIN tags t ON t.id = dt.tag_id"
            + " WHERE dt.document_id = d.id AND REPLACE(LOWER(t.name), 'đ', 'd') LIKE ? ESCAPE '!')";

    private static final String TAG_EQUAL_CONDITION = "EXISTS (SELECT 1 FROM document_tags dt JOIN tags t ON t.id = dt.tag_id"
            + " WHERE dt.document_id = d.id AND LOWER(t.name) = ?)";

    private final JdbcTemplate jdbcTemplate;
    private final DocumentRepository documentRepository;

    public DocumentSearchRepositoryImpl(JdbcTemplate jdbcTemplate, DocumentRepository documentRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.documentRepository = documentRepository;
    }

    @Override
    public Page<Document> search(String keyword, Long categoryId, String accessType, Long institutionId,
            Long majorId, Long subjectId, String tag, String order, int page, int size) {

        // Danh sách giá trị cho các dấu "?" trong câu SQL (theo đúng thứ tự)
        List<Object> params = new ArrayList<>();

        // ---- Bước 1: Ghép phần FROM ... WHERE ----
        StringBuilder where = new StringBuilder();
        where.append(" FROM documents d JOIN categories c ON c.id = d.category_id");
        where.append(" WHERE d.status = 'PUBLISHED' AND c.active = true");

        addEqualFilter(where, params, "d.category_id", categoryId);
        addEqualFilter(where, params, "d.institution_id", institutionId);
        addEqualFilter(where, params, "d.major_id", majorId);
        addEqualFilter(where, params, "d.subject_id", subjectId);

        if (!accessType.isBlank()) {
            where.append(" AND d.access_type = ?");
            params.add(accessType);
        }

        // Tìm theo từ khóa (không tìm mô tả vì dài, dễ ra kết quả lạc đề):
        // - tiêu đề / nhãn: mọi từ phải có mặt (không cần liền nhau)
        // - tóm tắt: phải chứa nguyên cụm liền nhau (từ rải rác trong câu dễ khớp nhầm)
        // Dấu phẩy tách nhiều cụm tìm thay thế nhau.
        if (!keyword.isBlank()) {
            where.append(" AND (").append(TextUtils.wordsCondition(keyword, params, "d.title", TAG_LIKE_CONDITION))
                    .append(" OR ").append(TextUtils.phraseCondition(keyword, params, "d.summary")).append(")");
        }

        // Lọc theo đúng một nhãn
        if (tag != null && !tag.isBlank()) {
            where.append(" AND ").append(TAG_EQUAL_CONDITION);
            params.add(tag.trim().toLowerCase(Locale.ROOT));
        }

        // ---- Bước 2: Đếm tổng số kết quả ----
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*)" + where, Long.class, params.toArray());

        // ---- Bước 3: Lấy ID của trang hiện tại ----
        String orderBy = getOrderBy(order);
        // Có từ khóa, xếp hạng: 0 = tiêu đề chứa nguyên cụm liền nhau (VD "mạng máy tính"),
        // 1 = tiêu đề có đủ các từ, 2 = khớp nhãn, 3 = chỉ khớp tóm tắt;
        // cùng mức thì theo cách sắp xếp người dùng chọn (mới nhất, phổ biến...)
        if (!keyword.isBlank()) {
            String phrase = TextUtils.phraseCondition(keyword, params, "d.title");
            String titleWords = TextUtils.wordsCondition(keyword, params, "d.title");
            String tagWords = TextUtils.wordsCondition(keyword, params, "d.title", TAG_LIKE_CONDITION);
            orderBy = "(CASE WHEN " + phrase + " THEN 0 WHEN (" + titleWords + ") THEN 1 WHEN (" + tagWords
                    + ") THEN 2 ELSE 3 END), " + orderBy;
        }
        if (order.equals("popular")) {
            // Phổ biến = nhiều lượt tải nhất trong 7 ngày gần đây
            LocalDateTime sevenDaysAgo = TimeUtils.now().minusDays(7);
            params.add(Timestamp.valueOf(sevenDaysAgo));
        }
        params.add(size); // LIMIT
        params.add((long) page * size); // OFFSET

        String idQuery = "SELECT d.id" + where + " ORDER BY " + orderBy + " LIMIT ? OFFSET ?";
        List<Long> ids = jdbcTemplate.query(idQuery, (row, rowNumber) -> row.getLong(1), params.toArray());

        // ---- Bước 4: Tải Document theo ID và giữ đúng thứ tự ----
        Map<Long, Document> documentsById = new HashMap<>();
        for (Document document : documentRepository.findAllById(ids)) {
            documentsById.put(document.getId(), document);
        }

        List<Document> orderedDocuments = new ArrayList<>();
        for (Long id : ids) {
            orderedDocuments.add(documentsById.get(id));
        }

        long totalCount = total != null ? total : 0;
        return new PageImpl<>(orderedDocuments, PageRequest.of(page, size), totalCount);
    }

    @Override
    public List<Document> related(Long documentId, int limit) {
        // Điểm của từng tài liệu ứng viên "o" so với tài liệu gốc "src"
        String score = "(CASE WHEN o.subject_id IS NOT NULL AND o.subject_id = src.subject_id THEN 5 ELSE 0 END)"
                + " + 2 * (SELECT COUNT(*) FROM document_tags a JOIN document_tags b ON b.tag_id = a.tag_id"
                + "        WHERE a.document_id = src.id AND b.document_id = o.id)"
                + " + (CASE WHEN o.category_id = src.category_id THEN 3 ELSE 0 END)"
                + " + (CASE WHEN o.major_id IS NOT NULL AND o.major_id = src.major_id THEN 1 ELSE 0 END)";
        String sql = "SELECT o.id, " + score + " AS score"
                + " FROM documents src JOIN documents o ON o.id <> src.id"
                + " JOIN categories c ON c.id = o.category_id"
                + " WHERE src.id = ? AND o.status = 'PUBLISHED' AND c.active = true"
                + " HAVING score > 0"
                + " ORDER BY score DESC,"
                + " (SELECT COUNT(*) FROM document_downloads dl WHERE dl.document_id = o.id) DESC,"
                + " o.published_at DESC, o.id DESC"
                + " LIMIT ?";
        List<Long> ids = jdbcTemplate.query(sql, (row, rowNumber) -> row.getLong(1), documentId, limit);

        Map<Long, Document> documentsById = new HashMap<>();
        for (Document document : documentRepository.findAllById(ids)) {
            documentsById.put(document.getId(), document);
        }
        List<Document> ordered = new ArrayList<>();
        for (Long id : ids) {
            ordered.add(documentsById.get(id));
        }
        return ordered;
    }

    /** Thêm điều kiện "AND cột = ?" nếu giá trị khác null. */
    private void addEqualFilter(StringBuilder where, List<Object> params, String column, Long value) {
        if (value != null) {
            where.append(" AND ").append(column).append(" = ?");
            params.add(value);
        }
    }

    /** Chọn cách sắp xếp. */
    private String getOrderBy(String order) {
        switch (order) {
        case "title":
            return "d.title ASC, d.id DESC";
        case "featured":
            return "d.featured DESC, d.published_at DESC, d.id DESC";
        case "popular":
            return "(SELECT COUNT(*) FROM document_downloads dl"
                    + " WHERE dl.document_id = d.id AND dl.created_at >= ?) DESC, d.id DESC";
        default:
            return "d.published_at DESC, d.id DESC"; // Mới nhất
        }
    }
}
