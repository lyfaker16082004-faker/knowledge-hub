package com.knowledge.app.controller.admin;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.common.response.PageResponse;
import com.knowledge.app.model.dto.response.admin.AdminProOrderItem;
import com.knowledge.app.model.dto.response.admin.ProStats;
import com.knowledge.app.service.admin.ProAdminService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** API admin: đơn Pro và doanh thu. */
@RestController
@Validated
@RequestMapping("/api/admin/pro")
@PreAuthorize("hasRole('ADMIN')")
public class ProAdminController {

    private final ProAdminService proAdminService;

    public ProAdminController(ProAdminService proAdminService) {
        this.proAdminService = proAdminService;
    }

    /** GET /api/admin/pro/orders?status=&q=&userId=&page=&size= - Danh sách đơn Pro. */
    @GetMapping("/orders")
    public ApiResponse<PageResponse<AdminProOrderItem>> orders(
            @RequestParam(defaultValue = "") @Pattern(regexp = "|PENDING|PAID|FAILED|CANCELLED|GRANTED") String status,
            @RequestParam(defaultValue = "") @Size(max = 100) String q,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size) {
        return ApiResponse.ok(proAdminService.orders(status, q, userId, page, size));
    }

    /** GET /api/admin/pro/stats - Số tài khoản Pro, doanh thu, số đơn theo trạng thái. */
    @GetMapping("/stats")
    public ApiResponse<ProStats> stats() {
        return ApiResponse.ok(proAdminService.stats());
    }
}
