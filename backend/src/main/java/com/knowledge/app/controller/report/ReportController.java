package com.knowledge.app.controller.report;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.security.user.AccountPrincipal;
import com.knowledge.app.service.report.ReportService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Người dùng báo cáo nội dung vi phạm (Sprint 5 - US5.2).
 */
@RestController
public class ReportController {

    public record CreateReportRequest(
            @NotNull @Pattern(regexp = "POST|COMMENT|DOCUMENT") String targetType,
            @NotNull @Positive Long targetId,
            @NotNull @Pattern(regexp = "SPAM|FALSE_INFO|INAPPROPRIATE|COPYRIGHT|OTHER") String reason,
            @Size(max = 500) String detail) {
    }

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @PostMapping("/api/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Void> create(@AuthenticationPrincipal AccountPrincipal user,
            @Valid @RequestBody CreateReportRequest request) {
        reports.create(user.getId(), request.targetType(), request.targetId(), request.reason(), request.detail());
        return new ApiResponse<>(true, "Đã gửi báo cáo tới Ban quản trị. Cảm ơn bạn!", null);
    }
}
