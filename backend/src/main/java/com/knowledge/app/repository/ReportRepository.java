package com.knowledge.app.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.knowledge.app.model.entity.Report;

/** Truy vấn bảng reports. */
public interface ReportRepository extends JpaRepository<Report, Long> {

    boolean existsByReporterIdAndTargetTypeAndTargetIdAndStatus(Long reporterId, String targetType, Long targetId,
            String status);

    long countByStatus(String status);

    List<Report> findByTargetTypeAndTargetIdAndStatus(String targetType, Long targetId, String status);
}
