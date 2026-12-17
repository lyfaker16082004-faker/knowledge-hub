package com.knowledge.app.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledge.app.model.entity.Major;

/**
 * Truy vấn bảng ngành học (Spring Data JPA tự sinh câu SQL).
 */
public interface MajorRepository extends JpaRepository<Major, Long> {

    /**
     * Tìm ngành: tên không dấu chứa từ khóa, hoặc tên viết tắt bắt đầu bằng từ khóa (VD "cntt"),
     * hoặc mã ngành bắt đầu bằng từ khóa (VD "7480"). slug rỗng = mọi ngành.
     * Ngành đang chờ duyệt chỉ hiện với người đã đề xuất nó (userId).
     */
    @Query("""
            SELECT m FROM Major m
            WHERE (m.pending = false OR m.proposedBy = :userId)
              AND (:slug = '' OR m.slug LIKE CONCAT('%', :slug, '%')
                   OR m.initials LIKE CONCAT(:slug, '%') OR m.code LIKE CONCAT(:code, '%'))""")
    List<Major> search(@Param("slug") String slug, @Param("code") String code, @Param("userId") Long userId,
            Pageable pageable);

    /** Ngành đã duyệt (cho trang quản trị). */
    List<Major> findByPendingFalseOrderByNameAsc();

    Optional<Major> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
