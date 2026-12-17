package com.knowledge.app.controller.admin;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.common.response.PageResponse;
import com.knowledge.app.model.dto.request.catalog.CategoryOrderRequest;
import com.knowledge.app.model.dto.request.catalog.CategoryRequest;
import com.knowledge.app.model.dto.request.catalog.MergeTagRequest;
import com.knowledge.app.model.dto.request.catalog.SubjectRequest;
import com.knowledge.app.model.dto.request.catalog.TagRequest;
import com.knowledge.app.model.dto.response.catalog.AdminCategoryItem;
import com.knowledge.app.model.dto.response.catalog.AdminSubjectItem;
import com.knowledge.app.model.dto.response.catalog.AdminTagItem;
import com.knowledge.app.service.admin.CatalogAdminService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** API admin quản lý danh mục: chủ đề, môn học, thẻ. */
@RestController
@Validated
@RequestMapping("/api/admin/catalog")
@PreAuthorize("hasRole('ADMIN')")
public class CatalogAdminController {

    private final CatalogAdminService catalog;

    public CatalogAdminController(CatalogAdminService catalog) {
        this.catalog = catalog;
    }

    // ----- Chủ đề -----

    @GetMapping("/categories")
    public ApiResponse<List<AdminCategoryItem>> categories() {
        return ApiResponse.ok(catalog.categories());
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<List<AdminCategoryItem>> createCategory(@Valid @RequestBody CategoryRequest request) {
        catalog.createCategory(request);
        return new ApiResponse<>(true, "Đã thêm chủ đề", catalog.categories());
    }

    @PutMapping("/categories/{id}")
    public ApiResponse<List<AdminCategoryItem>> updateCategory(@PathVariable Long id,
            @Valid @RequestBody CategoryRequest request) {
        catalog.updateCategory(id, request);
        return new ApiResponse<>(true, "Đã lưu chủ đề", catalog.categories());
    }

    /** PUT /api/admin/catalog/categories/order - Lưu thứ tự mới (danh sách id từ trên xuống). */
    @PutMapping("/categories/order")
    public ApiResponse<List<AdminCategoryItem>> reorderCategories(@Valid @RequestBody CategoryOrderRequest request) {
        catalog.reorderCategories(request.ids());
        return new ApiResponse<>(true, "Đã lưu thứ tự", catalog.categories());
    }

    // ----- Môn học -----

    @GetMapping("/subjects")
    public ApiResponse<List<AdminSubjectItem>> subjects() {
        return ApiResponse.ok(catalog.subjects());
    }

    @PostMapping("/subjects")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<List<AdminSubjectItem>> createSubject(@Valid @RequestBody SubjectRequest request) {
        catalog.createSubject(request);
        return new ApiResponse<>(true, "Đã thêm môn học", catalog.subjects());
    }

    @PutMapping("/subjects/{id}")
    public ApiResponse<List<AdminSubjectItem>> updateSubject(@PathVariable Long id,
            @Valid @RequestBody SubjectRequest request) {
        catalog.updateSubject(id, request);
        return new ApiResponse<>(true, "Đã lưu môn học", catalog.subjects());
    }

    @DeleteMapping("/subjects/{id}")
    public ApiResponse<List<AdminSubjectItem>> deleteSubject(@PathVariable Long id) {
        catalog.deleteSubject(id);
        return new ApiResponse<>(true, "Đã xóa môn học", catalog.subjects());
    }

    // ----- Thẻ -----

    /** GET /api/admin/catalog/tags?q=&unused=&page=&size= - Thẻ dùng nhiều nhất trước. */
    @GetMapping("/tags")
    public ApiResponse<PageResponse<AdminTagItem>> tags(@RequestParam(defaultValue = "") @Size(max = 80) String q,
            @RequestParam(defaultValue = "false") boolean unused,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return ApiResponse.ok(catalog.tags(q, unused, page, size));
    }

    /** POST /api/admin/catalog/tags {name} - Thêm thẻ mới. */
    @PostMapping("/tags")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Void> createTag(@Valid @RequestBody TagRequest request) {
        catalog.createTag(request.name());
        return new ApiResponse<>(true, "Đã thêm thẻ", null);
    }

    /** POST /api/admin/catalog/tags/{id}/merge {targetId} - Gộp thẻ {id} vào thẻ đích. */
    @PostMapping("/tags/{id}/merge")
    public ApiResponse<Void> mergeTag(@PathVariable Long id, @Valid @RequestBody MergeTagRequest request) {
        catalog.mergeTag(id, request.targetId());
        return new ApiResponse<>(true, "Đã gộp thẻ", null);
    }

    @DeleteMapping("/tags/{id}")
    public ApiResponse<Void> deleteTag(@PathVariable Long id) {
        catalog.deleteTag(id);
        return new ApiResponse<>(true, "Đã xóa thẻ", null);
    }
}
