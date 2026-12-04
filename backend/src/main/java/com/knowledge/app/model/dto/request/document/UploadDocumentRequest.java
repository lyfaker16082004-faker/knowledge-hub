package com.knowledge.app.model.dto.request.document;

import jakarta.validation.constraints.*;

/**
 * Thông tin của tài liệu khi đăng mới: tên, tóm tắt, chủ đề, mức độ, loại tải (FREE/PRO), trường/khoa, môn học, nhãn.
 */
public record UploadDocumentRequest(
        @NotBlank @Size(max = 255) String title, @NotBlank @Size(max = 1500) String summary,
        @Size(max = 10000) String description, @NotNull @Positive Long categoryId,
        @Pattern(regexp = "BEGINNER|INTERMEDIATE|ADVANCED") String level,
        @NotBlank @Pattern(regexp = "FREE|PRO") String accessType,
        @Positive Long institutionId, @Positive Long facultyId, @Positive Long subjectId,
        @Size(max = 5) java.util.List<@NotBlank @Size(max = 80) String> tags) {
}
