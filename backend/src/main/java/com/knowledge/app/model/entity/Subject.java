package com.knowledge.app.model.entity;

import com.knowledge.app.model.entity.base.ProposableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Môn học (bảng "subjects").
 */
@Entity
@Table(name = "subjects", uniqueConstraints = {
        @UniqueConstraint(name = "uk_subjects_name", columnNames = { "name" }),
        @UniqueConstraint(name = "uk_subjects_slug", columnNames = { "slug" })
})
public class Subject extends ProposableEntity {

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 160)
    private String slug;

    /** Chủ đề chứa môn này (VD môn "Hệ điều hành" thuộc chủ đề "Khoa học máy tính"). */
    @ManyToOne
    @JoinColumn(name = "category_id")
    private Category category;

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

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }
}
