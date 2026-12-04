package com.knowledge.app.model.dto.request.catalog;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;

/** Thứ tự mới của các chủ đề: danh sách id từ trên xuống dưới. */
public record CategoryOrderRequest(@NotEmpty List<Long> ids) {
}
