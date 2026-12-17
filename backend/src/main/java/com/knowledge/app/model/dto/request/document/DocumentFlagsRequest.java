package com.knowledge.app.model.dto.request.document;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

/** Admin đổi nhanh quyền tải (FREE/PRO) và đánh dấu nổi bật. Trường nào null thì giữ nguyên. */
public record DocumentFlagsRequest(
        @NotNull @PositiveOrZero Long version,
        @Pattern(regexp = "FREE|PRO") String accessType,
        Boolean featured) {
}
