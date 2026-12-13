package com.knowledge.app.model.entity;

import java.time.LocalDateTime;

import jakarta.persistence.*;

/**
 * Bảng document_vectors: vector TF-IDF của mỗi tài liệu đã duyệt, dùng cho mục "Gợi ý cho bạn".
 *
 * - Không do web ghi: script Python recommender-lab/src/build_vectors.py tạo lại TOÀN BỘ bảng mỗi lần chạy
 *   (khi duyệt / gỡ tài liệu và mỗi đêm), vì tách từ tiếng Việt chỉ làm được bên Python.
 * - vector: dạng "chỉ_số:trọng_số chỉ_số:trọng_số ...", đã chuẩn hóa độ dài = 1. Chỉ số là vị trí của từ trong
 *   từ điển của lần chạy đó, nên chỉ so sánh được các vector cùng built_at.
 * - Không có khóa ngoại: tài liệu bị gỡ sau khi tạo vector thì backend tự bỏ qua khi gợi ý.
 */
@Entity
@Table(name = "document_vectors")
public class DocumentVector {

    @Id
    @Column(name = "document_id", nullable = false)
    private Long documentId;

    @Column(name = "model", nullable = false, length = 20)
    private String model; // tfidf

    @Column(name = "term_count", nullable = false)
    private Integer termCount; // Số từ khác 0 trong vector

    @Column(name = "vector", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String vector;

    @Column(name = "built_at", nullable = false)
    private LocalDateTime builtAt; // Thời điểm tạo (UTC), giống nhau cho cả bộ

    public Long getDocumentId() {
        return documentId;
    }

    public String getModel() {
        return model;
    }

    public Integer getTermCount() {
        return termCount;
    }

    public String getVector() {
        return vector;
    }

    public LocalDateTime getBuiltAt() {
        return builtAt;
    }
}
