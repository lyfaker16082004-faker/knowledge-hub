package com.knowledge.app.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledge.app.model.entity.DocumentView;

/**
 * Truy vấn bảng lượt xem tài liệu (Spring Data JPA tự sinh câu SQL).
 */
public interface DocumentViewRepository extends JpaRepository<DocumentView, Long> {
    long countByDocumentId(Long documentId);

    /** Người này đã xem tài liệu này sau thời điểm `since` chưa? (chống đếm trùng) */
    boolean existsByDocumentIdAndViewerIdAndViewedAtAfter(Long documentId, Long viewerId, LocalDateTime since);

    boolean existsByDocumentIdAndVisitorHashAndViewedAtAfter(Long documentId, String visitorHash,
            LocalDateTime since);

    long countByViewedAtAfter(LocalDateTime since);

    /** Số tài liệu khác nhau người này đã xem. */
    @Query("select count(distinct v.document.id) from DocumentView v where v.viewer.id = :viewer")
    long countDistinctDocumentsByViewer(@Param("viewer") Long viewerId);

    /** Tổng lượt xem các tài liệu của một tác giả. */
    @Query("select count(v) from DocumentView v where v.document.author.id = :author")
    long countByAuthor(@Param("author") Long authorId);

    /**
     * Tài liệu người dùng xem gần đây, mỗi tài liệu một dòng: [document_id, lần xem cuối].
     * Chỉ lấy tài liệu còn đang công bố.
     */
    @Query("""
            select v.document.id, max(v.viewedAt) from DocumentView v
            where v.viewer.id = :viewer and v.document.status = 'PUBLISHED'
            group by v.document.id
            order by max(v.viewedAt) desc
            """)
    Page<Object[]> recentByViewer(@Param("viewer") Long viewerId, Pageable pageable);

    /** Số lượt xem theo nguồn vào trang trong khoảng thời gian: [source, số lượt]. */
    @Query("""
            select v.source, count(v) from DocumentView v
            where v.viewedAt >= :since
            group by v.source
            order by count(v) desc
            """)
    List<Object[]> countBySource(@Param("since") LocalDateTime since);
}
