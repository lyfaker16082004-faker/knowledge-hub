package com.knowledge.app.controller.organization;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.security.user.AccountPrincipal;
import com.knowledge.app.service.organization.OrganizationService;
import com.knowledge.app.service.organization.OrganizationService.InstitutionOption;
import com.knowledge.app.service.organization.OrganizationService.MajorOption;

/**
 * API công khai: tìm trường và ngành học (dùng cho các ô chọn ở form đăng ký, hồ sơ, bộ lọc thư viện...).
 */
@RestController
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    /**
     * Tìm trường / tổ chức. VD: /api/institutions?q=bach khoa hcm&limit=20
     * (tìm theo tên, tên viết tắt, mã trường, tỉnh/thành). Không có q: "Khác" và các trường đầu danh sách.
     */
    @GetMapping("/api/institutions")
    public ApiResponse<List<InstitutionOption>> institutions(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "20") int limit,
            @AuthenticationPrincipal AccountPrincipal user) {
        return ApiResponse.ok(organizationService.search(q, limit, AccountPrincipal.idOf(user)));
    }

    /** Thông tin một trường (để hiện tên trường đang chọn). */
    @GetMapping("/api/institutions/{id}")
    public ApiResponse<InstitutionOption> institution(@PathVariable Long id) {
        return ApiResponse.ok(organizationService.option(id));
    }

    /** Tìm ngành học. VD: /api/majors?q=cong nghe&limit=20 (tìm theo tên không dấu hoặc mã ngành). */
    @GetMapping("/api/majors")
    public ApiResponse<List<MajorOption>> majors(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "20") int limit,
            @AuthenticationPrincipal AccountPrincipal user) {
        return ApiResponse.ok(organizationService.searchMajors(q, limit, AccountPrincipal.idOf(user)));
    }

    /** Thông tin một ngành (để hiện tên ngành đang chọn). */
    @GetMapping("/api/majors/{id}")
    public ApiResponse<MajorOption> major(@PathVariable Long id) {
        return ApiResponse.ok(organizationService.majorOption(id));
    }
}
