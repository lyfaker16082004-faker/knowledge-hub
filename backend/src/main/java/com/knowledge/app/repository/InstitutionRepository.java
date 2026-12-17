package com.knowledge.app.repository;

import com.knowledge.app.model.entity.Institution;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Truy vấn bảng trường / tổ chức trong database (Spring Data JPA tự sinh câu SQL).
 * Tìm kiếm theo từ khóa (tên, tên viết tắt, mã) nằm ở OrganizationService (dùng JdbcTemplate).
 */
public interface InstitutionRepository extends JpaRepository<Institution, Long> {
    /** Trường đã duyệt (cho trang quản trị). */
    List<Institution> findByPendingFalseOrderByNameAsc();

    Optional<Institution> findFirstByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    long countByType(String type);
}
