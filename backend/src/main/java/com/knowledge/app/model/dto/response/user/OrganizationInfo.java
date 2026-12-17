package com.knowledge.app.model.dto.response.user;

/**
 * Thông tin trường / ngành của người dùng.
 */
public record OrganizationInfo(
        Long institutionId,
        String institutionName,
        String institutionType, // UNIVERSITY, COMPANY, OTHER
        Long majorId,
        String majorName) {
}
