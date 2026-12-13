package com.knowledge.app.controller.admin;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.model.dto.request.proposal.ProposalDecisionRequest;
import com.knowledge.app.service.proposal.ProposalService;
import com.knowledge.app.service.proposal.ProposalService.ProposalItem;
import com.knowledge.app.service.proposal.ProposalService.Type;

import jakarta.validation.Valid;

/**
 * ADMIN xử lý đề xuất trường / ngành / môn học của người dùng.
 * type trong URL: institution, major hoặc subject. Mỗi thao tác trả về danh sách đề xuất còn lại.
 */
@RestController
@RequestMapping("/api/admin/proposals")
public class ProposalAdminController {

    private final ProposalService proposalService;

    public ProposalAdminController(ProposalService proposalService) {
        this.proposalService = proposalService;
    }

    @GetMapping
    public ApiResponse<List<ProposalItem>> list() {
        return ApiResponse.ok(proposalService.pending());
    }

    /** Duyệt; body {name} không bắt buộc để sửa tên trước khi duyệt. */
    @PostMapping("/{type}/{id}/approve")
    public ApiResponse<List<ProposalItem>> approve(@PathVariable String type, @PathVariable Long id,
            @Valid @RequestBody(required = false) ProposalDecisionRequest request) {
        proposalService.approve(Type.of(type), id, request != null ? request.name() : null);
        return new ApiResponse<>(true, "Đã duyệt", proposalService.pending());
    }

    /** Gộp vào mục đã có; body {targetId}. */
    @PostMapping("/{type}/{id}/merge")
    public ApiResponse<List<ProposalItem>> merge(@PathVariable String type, @PathVariable Long id,
            @Valid @RequestBody ProposalDecisionRequest request) {
        proposalService.merge(Type.of(type), id, request.targetId());
        return new ApiResponse<>(true, "Đã gộp", proposalService.pending());
    }

    /** Từ chối (xóa đề xuất). */
    @DeleteMapping("/{type}/{id}")
    public ApiResponse<List<ProposalItem>> reject(@PathVariable String type, @PathVariable Long id) {
        proposalService.reject(Type.of(type), id);
        return new ApiResponse<>(true, "Đã từ chối", proposalService.pending());
    }
}
