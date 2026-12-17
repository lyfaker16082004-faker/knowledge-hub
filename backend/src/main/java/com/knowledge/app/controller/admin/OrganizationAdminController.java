package com.knowledge.app.controller.admin;

import com.knowledge.app.service.organization.OrganizationAdminService;
import com.knowledge.app.service.organization.OrganizationAdminService.*;
import com.knowledge.app.common.response.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * API admin quản lý trường/tổ chức và ngành học. Chỉ ADMIN mới gọi được.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class OrganizationAdminController {
    private final OrganizationAdminService service;

    public OrganizationAdminController(OrganizationAdminService service) {
        this.service = service;
    }

    @GetMapping("/institutions")
    public ApiResponse<List<InstitutionInfo>> list() {
        return ApiResponse.ok(service.list());
    }

    @PostMapping("/institutions")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<InstitutionInfo> create(@Valid @RequestBody InstitutionRequest request) {
        return ApiResponse.ok(service.create(request));
    }

    @PutMapping("/institutions/{id}")
    public ApiResponse<InstitutionInfo> update(@PathVariable Long id, @Valid @RequestBody InstitutionRequest request) {
        return ApiResponse.ok(service.update(id, request));
    }

    @DeleteMapping("/institutions/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/majors")
    public ApiResponse<List<MajorInfo>> majors() {
        return ApiResponse.ok(service.majors());
    }

    @PostMapping("/majors")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MajorInfo> createMajor(@Valid @RequestBody MajorRequest request) {
        return ApiResponse.ok(service.createMajor(request));
    }

    @PutMapping("/majors/{id}")
    public ApiResponse<MajorInfo> updateMajor(@PathVariable Long id, @Valid @RequestBody MajorRequest request) {
        return ApiResponse.ok(service.updateMajor(id, request));
    }

    @DeleteMapping("/majors/{id}")
    public ApiResponse<Void> deleteMajor(@PathVariable Long id) {
        service.deleteMajor(id);
        return ApiResponse.ok(null);
    }
}
