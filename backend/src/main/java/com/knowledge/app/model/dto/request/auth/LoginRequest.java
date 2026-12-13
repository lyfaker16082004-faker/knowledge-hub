package com.knowledge.app.model.dto.request.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Dữ liệu đăng nhập. Trường "username" (giữ tên cũ cho tương thích) chỉ nhận địa chỉ email.
 */
public record LoginRequest(
        @NotBlank @Size(max = 254) String username,
        @NotBlank @Size(max = 72) String password) {
}
