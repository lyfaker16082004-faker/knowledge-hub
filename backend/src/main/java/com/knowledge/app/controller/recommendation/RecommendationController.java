package com.knowledge.app.controller.recommendation;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.security.user.AccountPrincipal;
import com.knowledge.app.service.admin.SystemStatsService;
import com.knowledge.app.service.recommendation.RecommendationService;
import com.knowledge.app.service.recommendation.RecommendationService.EngineStatus;
import com.knowledge.app.service.recommendation.RecommendationService.FacultyTrending;
import com.knowledge.app.service.recommendation.RecommendationService.PersonalRecommendations;
import com.knowledge.app.service.recommendation.RecommendationService.RebuildResult;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Sprint 5: gợi ý cá nhân hoá (US5.1) và thống kê hệ thống cho admin (US5.3).
 */
@RestController
@Validated
public class RecommendationController {

    private final RecommendationService recommendations;
    private final SystemStatsService stats;

    public RecommendationController(RecommendationService recommendations, SystemStatsService stats) {
        this.recommendations = recommendations;
        this.stats = stats;
    }

    @GetMapping("/api/recommendations/me")
    public ApiResponse<PersonalRecommendations> mine(@AuthenticationPrincipal AccountPrincipal user,
            @RequestParam(defaultValue = "10") @Min(1) @Max(20) int limit) {
        return ApiResponse.ok(recommendations.personal(user.getId(), limit));
    }

    @GetMapping("/api/recommendations/faculty-trending")
    public ApiResponse<FacultyTrending> faculty(@AuthenticationPrincipal AccountPrincipal user,
            @RequestParam(defaultValue = "10") @Min(1) @Max(20) int limit) {
        return ApiResponse.ok(recommendations.facultyTrending(user.getId(), limit));
    }

    @GetMapping("/api/admin/recommendations/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EngineStatus> status() {
        return ApiResponse.ok(recommendations.status());
    }

    @PostMapping("/api/admin/recommendations/rebuild")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<RebuildResult> rebuild() {
        RebuildResult result = recommendations.rebuild();
        if (result.exitCode() != 0) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Script Python báo lỗi (mã " + result.exitCode() + "): "
                            + result.output().substring(Math.max(0, result.output().length() - 300)));
        }
        return new ApiResponse<>(true, "Đã tính lại gợi ý cho " + result.status().users() + " người dùng", result);
    }

    @GetMapping("/api/admin/stats/overview")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<SystemStatsService.Overview> overview(
            @RequestParam(defaultValue = "6") @Min(1) @Max(24) int months) {
        return ApiResponse.ok(stats.overview(months));
    }
}
