package com.knowledge.app.model.entity;

import jakarta.persistence.*;

/**
 * Bảng user_recommendations: kết quả gợi ý do script Python (recommender/recommend.py) tính ra
 * từ bảng document_downloads (Collaborative Filtering - Sprint 5, US5.1).
 *
 * Backend chỉ ĐỌC bảng này. Mỗi lần chạy, script xoá kết quả cũ và ghi lại toàn bộ.
 */
@Entity
@Table(name = "user_recommendations", uniqueConstraints = {
        @UniqueConstraint(name = "uk_user_rec", columnNames = { "user_id", "document_id" }) }, indexes = {
                @Index(name = "idx_user_rec_user", columnList = "user_id,score") })
public class UserRecommendation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "document_id", nullable = false)
    private Long documentId;

    /** Điểm dự đoán (càng cao càng nên gợi ý). */
    @Column(name = "score", nullable = false)
    private Double score;

    /** Số người dùng "giống bạn" đã tải tài liệu này. */
    @Column(name = "neighbor_count", nullable = false)
    private Integer neighborCount;

    /** USER_CF (người giống bạn) hoặc ITEM_CF (tài liệu hay được tải cùng). */
    @Column(name = "source", nullable = false, length = 20)
    private String source;

    @Column(name = "created_at", nullable = false)
    private java.time.LocalDateTime createdAt;

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getDocumentId() { return documentId; }
    public Double getScore() { return score; }
    public Integer getNeighborCount() { return neighborCount; }
    public String getSource() { return source; }
    public java.time.LocalDateTime getCreatedAt() { return createdAt; }
}
