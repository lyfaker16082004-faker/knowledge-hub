package com.knowledge.app.repository;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledge.app.model.entity.Subject;

/**
 * Truy vấn bảng môn học trong database.
 */
public interface SubjectRepository extends JpaRepository<Subject, Long> {

    /**
     * Tìm môn có slug chứa từ khóa (VD: "cau-truc"); categoryId null = mọi chủ đề.
     * Môn đang chờ duyệt chỉ hiện với người đã đề xuất nó (userId).
     */
    @Query("""
            SELECT s FROM Subject s
            WHERE (s.pending = false OR s.proposedBy = :userId)
              AND (:categoryId IS NULL OR s.category.id = :categoryId)
              AND s.slug LIKE CONCAT('%', :slug, '%')""")
    List<Subject> search(@Param("slug") String slug, @Param("categoryId") Long categoryId,
            @Param("userId") Long userId, Pageable pageable);
}
