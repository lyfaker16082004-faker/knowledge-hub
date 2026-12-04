package com.knowledge.app.model.entity;

import com.knowledge.app.model.entity.base.BaseEntity;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Bảng roles: các vai trò ADMIN, MODERATOR, USER.
 */
@Entity
@Table(name = "roles", uniqueConstraints = { @UniqueConstraint(name = "uk_roles_name", columnNames = { "name" }) })
public class Role extends BaseEntity {
    @Column(name = "name", nullable = false, length = 40)
    private String name;

    @Column(name = "description", nullable = true, length = 255)
    private String description;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
