package com.knowledge.app.model.entity;

import java.time.LocalDateTime;

import com.knowledge.app.model.entity.base.BaseEntity;

import jakarta.persistence.*;

/**
 * Bảng document_views: mỗi lần mở trang chi tiết tài liệu lưu một dòng.
 *
 * - Người đã đăng nhập: lưu viewer_id.
 * - Khách: viewer_id để trống, lưu visitor_hash (mã băm của mã ngẫu nhiên trình duyệt tự tạo,
 *   không lưu IP hay thông tin cá nhân) để không đếm trùng khi tải lại trang.
 * - source: người xem vào trang từ đâu (related, library, search, home...), dùng để đo hiệu quả gợi ý.
 */
@Entity
@Table(name = "document_views", indexes = {
        @Index(name = "idx_document_views_document", columnList = "document_id, viewed_at"),
        @Index(name = "idx_document_views_viewer", columnList = "viewer_id, viewed_at"),
        @Index(name = "idx_document_views_visitor", columnList = "visitor_hash, viewed_at") })
public class DocumentView extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private Document document;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "viewer_id", nullable = true)
    private User viewer;

    @Column(name = "visitor_hash", nullable = true, length = 64)
    private String visitorHash;

    @Column(name = "source", nullable = false, length = 20)
    private String source;

    @Column(name = "viewed_at", nullable = false)
    private LocalDateTime viewedAt;

    public Document getDocument() {
        return document;
    }

    public void setDocument(Document value) {
        document = value;
    }

    public User getViewer() {
        return viewer;
    }

    public void setViewer(User value) {
        viewer = value;
    }

    public String getVisitorHash() {
        return visitorHash;
    }

    public void setVisitorHash(String value) {
        visitorHash = value;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String value) {
        source = value;
    }

    public LocalDateTime getViewedAt() {
        return viewedAt;
    }

    public void setViewedAt(LocalDateTime value) {
        viewedAt = value;
    }
}
