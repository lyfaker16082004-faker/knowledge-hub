package com.knowledge.app.model.entity;

import com.knowledge.app.model.entity.base.ProposableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Ngành học (bảng "majors"), dùng chung cho mọi trường.
 * VD: mã 7480201 - Công nghệ thông tin - lĩnh vực "Máy tính và CNTT".
 * Người dùng chọn Trường + Ngành; tài liệu cũng gắn với Trường + Ngành.
 */
@Entity
@Table(name = "majors", uniqueConstraints = {
        @UniqueConstraint(name = "uk_majors_code", columnNames = { "code" }),
        @UniqueConstraint(name = "uk_majors_name", columnNames = { "name" })
})
public class Major extends ProposableEntity {

    @Column(length = 20)
    private String code; // Mã ngành của Bộ GD&ĐT (ngành do người dùng đề xuất chưa có mã)

    @Column(nullable = false, length = 255)
    private String name;

    @Column(nullable = false, length = 255)
    private String slug; // Tên không dấu, dùng để tìm kiếm. VD: "cong-nghe-thong-tin"

    @Column(length = 30)
    private String initials; // Chữ cái đầu mỗi từ, để tìm theo viết tắt. VD: "cntt"

    @Column(length = 150)
    private String field; // Lĩnh vực / nhóm ngành

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getInitials() {
        return initials;
    }

    public void setInitials(String initials) {
        this.initials = initials;
    }

    public String getField() {
        return field;
    }

    public void setField(String field) {
        this.field = field;
    }
}
