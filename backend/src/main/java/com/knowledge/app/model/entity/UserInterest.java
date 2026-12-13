package com.knowledge.app.model.entity;

import com.knowledge.app.model.entity.base.BaseEntity;
import jakarta.persistence.*;

/**
 * Bảng user_interests: chủ đề người dùng chọn là "quan tâm" (không bắt buộc).
 * Dùng làm hồ sơ ban đầu cho mục "Gợi ý cho bạn" khi người dùng chưa xem / tải / lưu tài liệu nào.
 */
@Entity
@Table(name = "user_interests", uniqueConstraints = {
        @UniqueConstraint(name = "uk_user_interests_0", columnNames = { "user_id", "category_id" }) })
public class UserInterest extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    public User getUser() {
        return user;
    }

    public void setUser(User value) {
        user = value;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category value) {
        category = value;
    }
}
