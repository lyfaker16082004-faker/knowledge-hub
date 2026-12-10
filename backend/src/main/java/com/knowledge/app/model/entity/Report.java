package com.knowledge.app.model.entity;

import java.time.LocalDateTime;

import com.knowledge.app.model.entity.base.BaseEntity;

import jakarta.persistence.*;

/**
 * Bảng reports: người dùng cắm cờ một bài viết / bình luận / tài liệu vi phạm (Sprint 5 - US5.2).
 *
 * target_type + target_id trỏ tới nội dung bị báo cáo (POST, COMMENT, DOCUMENT).
 * Mỗi người chỉ có 1 báo cáo đang chờ xử lý cho cùng một nội dung.
 */
@Entity
@Table(name = "reports", indexes = {
        @Index(name = "idx_reports_status", columnList = "status"),
        @Index(name = "idx_reports_target", columnList = "target_type,target_id") })
public class Report extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    private User reporter;

    @Column(name = "target_type", nullable = false, length = 20)
    private String targetType; // POST, COMMENT, DOCUMENT

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "reason", nullable = false, length = 30)
    private String reason; // SPAM, FALSE_INFO, INAPPROPRIATE, COPYRIGHT, OTHER

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "resolution", length = 30)
    private String resolution; // HIDE, LOCK_AUTHOR, HIDE_AND_LOCK, DISMISS

    @Column(name = "admin_note", length = 500)
    private String adminNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handled_by_id")
    private User handledBy;

    @Column(name = "handled_at")
    private LocalDateTime handledAt;

    public User getReporter() { return reporter; }
    public void setReporter(User value) { reporter = value; }
    public String getTargetType() { return targetType; }
    public void setTargetType(String value) { targetType = value; }
    public Long getTargetId() { return targetId; }
    public void setTargetId(Long value) { targetId = value; }
    public String getReason() { return reason; }
    public void setReason(String value) { reason = value; }
    public String getDetail() { return detail; }
    public void setDetail(String value) { detail = value; }
    public String getStatus() { return status; }
    public void setStatus(String value) { status = value; }
    public String getResolution() { return resolution; }
    public void setResolution(String value) { resolution = value; }
    public String getAdminNote() { return adminNote; }
    public void setAdminNote(String value) { adminNote = value; }
    public User getHandledBy() { return handledBy; }
    public void setHandledBy(User value) { handledBy = value; }
    public LocalDateTime getHandledAt() { return handledAt; }
    public void setHandledAt(LocalDateTime value) { handledAt = value; }
}
