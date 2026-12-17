package com.knowledge.app.controller.proposal;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.controller.document.SubjectController.SubjectInfo;
import com.knowledge.app.model.dto.request.proposal.ProposalRequest;
import com.knowledge.app.security.user.AccountPrincipal;
import com.knowledge.app.service.organization.OrganizationService.InstitutionOption;
import com.knowledge.app.service.organization.OrganizationService.MajorOption;
import com.knowledge.app.service.proposal.ProposalService;

import jakarta.validation.Valid;

/**
 * Người dùng (đã đăng nhập) đề xuất trường / ngành / môn học còn thiếu, chờ admin duyệt.
 * Trả về mục vừa tạo (hoặc mục đã có nếu trùng tên) để ô chọn chọn luôn.
 */
@RestController
public class ProposalController {

    private final ProposalService proposalService;

    public ProposalController(ProposalService proposalService) {
        this.proposalService = proposalService;
    }

    @PostMapping("/api/proposals/institutions")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<InstitutionOption> institution(@AuthenticationPrincipal AccountPrincipal user,
            @Valid @RequestBody ProposalRequest request) {
        return new ApiResponse<>(true, "Đã gửi đề xuất, chờ admin duyệt",
                proposalService.proposeInstitution(user.getId(), request));
    }

    @PostMapping("/api/proposals/majors")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MajorOption> major(@AuthenticationPrincipal AccountPrincipal user,
            @Valid @RequestBody ProposalRequest request) {
        return new ApiResponse<>(true, "Đã gửi đề xuất, chờ admin duyệt",
                proposalService.proposeMajor(user.getId(), request));
    }

    @PostMapping("/api/proposals/subjects")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SubjectInfo> subject(@AuthenticationPrincipal AccountPrincipal user,
            @Valid @RequestBody ProposalRequest request) {
        return new ApiResponse<>(true, "Đã gửi đề xuất, chờ admin duyệt",
                proposalService.proposeSubject(user.getId(), request));
    }
}
