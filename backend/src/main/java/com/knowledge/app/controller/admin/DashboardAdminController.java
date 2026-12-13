package com.knowledge.app.controller.admin;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.model.dto.response.admin.DashboardStats;
import com.knowledge.app.service.admin.DashboardStatsService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Số liệu biểu đồ cho trang Tổng quan (#admin). */
@RestController
@RequestMapping("/api/admin/dashboard")
@Validated
@PreAuthorize("hasRole('ADMIN')")
public class DashboardAdminController {

    private final DashboardStatsService dashboardStatsService;

    public DashboardAdminController(DashboardStatsService dashboardStatsService) {
        this.dashboardStatsService = dashboardStatsService;
    }

    /** GET /api/admin/dashboard?days=30 - Hoạt động theo ngày, doanh thu 6 tháng, tài liệu theo chủ đề, top trường. */
    @GetMapping
    public ApiResponse<DashboardStats> stats(@RequestParam(defaultValue = "30") @Min(7) @Max(90) int days) {
        return ApiResponse.ok(dashboardStatsService.stats(days));
    }
}
