package com.knowledge.app.model.entity;

import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.model.entity.base.BaseEntity;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Bảng users: tài khoản người dùng.
 * - Phần đăng nhập: username, email, mật khẩu đã mã hoá, trạng thái.
 * - Phần hồ sơ: tên hiển thị, giới thiệu, ảnh đại diện, trường / khoa (có thể để trống).
 * - Pro: pro_until là hạn tài khoản Pro (null = tài khoản thường). Pro tải được tài liệu PRO.
 */
@Entity
@Table(name = "users")
public class User extends BaseEntity {
    @Column(name = "username", nullable = false, length = 50, unique = true)
    private String username;

    @Column(name = "email", nullable = false, length = 254, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "email_verified", nullable = false)
    private Boolean emailVerified;

    @Column(name = "last_login_at", nullable = true)
    private LocalDateTime lastLoginAt;

    @Column(name = "auth_version", nullable = false)
    private Long authVersion = 0L;

    /** Hạn dùng Pro. null hoặc đã qua = tài khoản thường. */
    @Column(name = "pro_until")
    private LocalDateTime proUntil;

    // ===================== Hồ sơ =====================

    @Column(name = "display_name", length = 100)
    private String displayName;

    @Column(name = "bio", columnDefinition = "TEXT")
    private String bio;

    @Column(name = "avatar_url", length = 2048)
    private String avatarUrl;

    /** Nhiều người dùng học cùng một trường. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "institution_id")
    private Institution institution;

    /** Nhiều người dùng học cùng một khoa. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "faculty_id")
    private Faculty faculty;

    public LocalDateTime getProUntil() {
        return proUntil;
    }

    public void setProUntil(LocalDateTime proUntil) {
        this.proUntil = proUntil;
    }

    /** Đang là Pro khi có hạn và hạn còn ở tương lai. */
    public boolean isPro() {
        return proUntil != null && proUntil.isAfter(TimeUtils.now());
    }

    public Long getAuthVersion() {
        return authVersion;
    }

    public void setAuthVersion(Long value) {
        authVersion = value;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Boolean getEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(Boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(LocalDateTime lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public Faculty getFaculty() {
        return faculty;
    }

    public void setFaculty(Faculty faculty) {
        this.faculty = faculty;
    }
}
