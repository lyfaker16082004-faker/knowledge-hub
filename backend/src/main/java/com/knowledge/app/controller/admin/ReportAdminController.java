package com.knowledge.app.controller.admin;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.common.response.PageResponse;
import com.knowledge.app.security.user.AccountPrincipal;
import com.knowledge.app.service.report.ReportService;
import com.knowledge.app.service.report.ReportService.HandleResult;
import com.knowledge.app.service.report.ReportService.ReportGroup;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Kiểm duyệt nội dung bị báo cáo (Sprint 5 - US5.4). Chỉ ADMIN.
 */
@RestController
@Validated
@RequestMapping("/api/admin/reports")
@PreAuthorize("hasRole('ADMIN')")
public class ReportAdminController {

    public record HandleRequest(@NotNull @Pattern(regexp = "HIDE|LOCK_AUTHOR|HIDE_AND_LOCK|DISMISS") String action,
            @Size(max = 500) String note) {
    }

    private final ReportService reports;

    public ReportAdminController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping
    public ApiResponse<PageResponse<ReportGroup>> list(
            @RequestParam(defaultValue = "PENDING") @Pattern(regexp = "PENDING|RESOLVED|DISMISSED") String status,
            @RequestParam(defaultValue = "") @Pattern(regexp = "|POST|COMMENT|DOCUMENT") String type,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size) {
        return ApiResponse.ok(reports.list(status, type, page, size));
    }

    /** Số nội dung đang chờ xử lý (hiện số trên menu admin). */
    @GetMapping("/pending-count")
    public ApiResponse<Long> pendingCount() {
        return ApiResponse.ok(reports.pendingTargets());
    }

    @PostMapping("/{type}/{targetId}/handle")
    public ApiResponse<HandleResult> handle(@AuthenticationPrincipal AccountPrincipal admin,
            @PathVariable @Pattern(regexp = "POST|COMMENT|DOCUMENT") String type,
            @PathVariable @Positive Long targetId, @Valid @RequestBody HandleRequest request) {
        HandleResult result = reports.handle(admin.getId(), type, targetId, request.action(), request.note());
        return new ApiResponse<>(true, result.message(), result);
    }
}
