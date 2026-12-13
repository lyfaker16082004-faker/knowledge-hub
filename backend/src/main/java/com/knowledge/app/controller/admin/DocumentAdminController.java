package com.knowledge.app.controller.admin;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.model.dto.request.document.DocumentFlagsRequest;
import com.knowledge.app.model.dto.response.admin.TopDownloadItem;
import com.knowledge.app.model.dto.response.admin.TopViewItem;
import com.knowledge.app.model.dto.response.document.ManagedDocument;
import com.knowledge.app.security.user.AccountPrincipal;
import com.knowledge.app.service.admin.DownloadStatsService;
import com.knowledge.app.service.admin.ViewStatsService;
import com.knowledge.app.service.document.DocumentService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** API admin bổ sung cho kho tài liệu: đổi nhanh Miễn phí/Pro, nổi bật, thống kê lượt tải và lượt xem. */
@RestController
@Validated
@RequestMapping("/api/admin/documents")
@PreAuthorize("hasRole('ADMIN')")
public class DocumentAdminController {

    /** Kết quả thống kê: tổng lượt tải trong kỳ và danh sách tài liệu tải nhiều nhất. */
    public record TopDownloads(int days, long total, List<TopDownloadItem> items) {
    }

    /** Kết quả thống kê: tổng lượt xem trong kỳ và danh sách tài liệu xem nhiều nhất. */
    public record TopViews(int days, long total, List<TopViewItem> items) {
    }

    private final DocumentService documentService;
    private final DownloadStatsService downloadStats;
    private final ViewStatsService viewStats;

    public DocumentAdminController(DocumentService documentService, DownloadStatsService downloadStats,
            ViewStatsService viewStats) {
        this.documentService = documentService;
        this.downloadStats = downloadStats;
        this.viewStats = viewStats;
    }

    /** PUT /api/admin/documents/{id}/flags {version, accessType?, featured?} */
    @PutMapping("/{id}/flags")
    public ApiResponse<ManagedDocument> flags(@AuthenticationPrincipal AccountPrincipal user, @PathVariable Long id,
            @Valid @RequestBody DocumentFlagsRequest request) {
        return ApiResponse.ok(documentService.flags(user.getId(), id, request.accessType(), request.featured(),
                request.version()));
    }

    /** GET /api/admin/documents/top-downloads?days=7|30|0&limit=10 */
    @GetMapping("/top-downloads")
    public ApiResponse<TopDownloads> topDownloads(@RequestParam(defaultValue = "7") @Min(0) @Max(366) int days,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return ApiResponse.ok(new TopDownloads(days, downloadStats.total(days), downloadStats.top(days, limit)));
    }

    /** GET /api/admin/documents/top-views?days=7|30|0&limit=10 */
    @GetMapping("/top-views")
    public ApiResponse<TopViews> topViews(@RequestParam(defaultValue = "7") @Min(0) @Max(366) int days,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return ApiResponse.ok(new TopViews(days, viewStats.total(days), viewStats.top(days, limit)));
    }
}
