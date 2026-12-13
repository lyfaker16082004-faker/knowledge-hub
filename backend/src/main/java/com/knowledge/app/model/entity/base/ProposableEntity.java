package com.knowledge.app.model.entity.base;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

/**
 * Lớp cha cho danh mục mà người dùng được đề xuất thêm (trường, ngành, môn học).
 *
 * - pending = true: người dùng đề xuất, đang chờ admin duyệt. Chỉ người đề xuất tìm thấy mục này.
 * - proposedBy: id người đề xuất (null = admin thêm hoặc dữ liệu có sẵn).
 * Admin duyệt (pending = false), gộp vào mục đã có, hoặc từ chối ở trang Quản trị → Đề xuất.
 */
@MappedSuperclass
public abstract class ProposableEntity extends BaseEntity {

    @Column(nullable = false, columnDefinition = "bit(1) default 0")
    private boolean pending;

    @Column(name = "proposed_by")
    private Long proposedBy;

    public boolean isPending() {
        return pending;
    }

    public void setPending(boolean pending) {
        this.pending = pending;
    }

    public Long getProposedBy() {
        return proposedBy;
    }

    public void setProposedBy(Long proposedBy) {
        this.proposedBy = proposedBy;
    }
}
