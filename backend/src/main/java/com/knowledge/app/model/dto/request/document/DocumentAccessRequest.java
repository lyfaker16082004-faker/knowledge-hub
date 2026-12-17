package com.knowledge.app.model.dto.request.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

/** Người đăng đổi nhanh quyền tải tài liệu của mình: FREE (miễn phí) hoặc PRO. */
public record DocumentAccessRequest(
        @NotNull @PositiveOrZero Long version,
        @NotBlank @Pattern(regexp = "FREE|PRO") String accessType) {
}
