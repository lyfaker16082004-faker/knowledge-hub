package com.knowledge.app.controller.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import com.knowledge.app.common.response.*;
import com.knowledge.app.model.dto.request.pro.BuyProRequest;
import com.knowledge.app.model.dto.request.user.*;
import com.knowledge.app.model.dto.response.user.UserResponse;
import com.knowledge.app.model.dto.response.admin.UserActivity;
import com.knowledge.app.service.admin.UserActivityService;
import com.knowledge.app.service.user.ProService;
import com.knowledge.app.service.user.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * API admin quản lý tài khoản người dùng. Chỉ ADMIN mới gọi được.
 */
@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {
    private final UserService users;

    private final ProService proService;

    private final UserActivityService activity;

    public AdminUserController(UserService users, ProService proService, UserActivityService activity) {
        this.users = users;
        this.proService = proService;
        this.activity = activity;
    }

    /** GET /api/admin/users/pro-count - Số tài khoản Pro còn hạn (hiện trên tab lọc). */
    @GetMapping("/pro-count")
    public ApiResponse<Long> proCount() {
        return ApiResponse.ok(proService.countPro());
    }

    /** POST /api/admin/users/{id}/pro - Admin cấp hoặc gia hạn Pro thủ công (1 tháng / 1 năm). */
    @PostMapping("/{id}/pro")
    public ApiResponse<UserResponse> grantPro(@PathVariable Long id, @Valid @RequestBody BuyProRequest request) {
        proService.grant(id, request.plan());
        return new ApiResponse<>(true, "Đã cấp Pro cho tài khoản", users.get(id));
    }

    /** DELETE /api/admin/users/{id}/pro - Admin hủy Pro của một tài khoản. */
    @DeleteMapping("/{id}/pro")
    public ApiResponse<UserResponse> cancelPro(@PathVariable Long id) {
        proService.cancel(id);
        return new ApiResponse<>(true, "Đã hủy Pro của tài khoản", users.get(id));
    }

    @GetMapping
    public ApiResponse<PageResponse<UserResponse>> list(@RequestParam(defaultValue = "") @Size(max = 100) String q,
            @RequestParam(defaultValue = "false") boolean pro,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(users.list(q, pro, page, size));
    }

    /** GET /api/admin/users/{id}/activity - Số tài liệu, lượt tải, bài viết, theo dõi... của tài khoản. */
    @GetMapping("/{id}/activity")
    public ApiResponse<UserActivity> activity(@PathVariable Long id) {
        return ApiResponse.ok(activity.of(id));
    }

    @GetMapping("/{id}")
    public ApiResponse<UserResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(users.get(id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<UserResponse> delete(@PathVariable Long id) {
        return new ApiResponse<>(true, "Đã xóa mềm tài khoản và thu hồi đăng nhập", users.softDelete(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UserResponse> create(@Valid @RequestBody AdminCreateUserRequest request) {
        return ApiResponse.ok(users.create(request));
    }

    @PutMapping("/{id}")
    public ApiResponse<UserResponse> update(@PathVariable Long id, @Valid @RequestBody AdminUpdateUserRequest request) {
        return ApiResponse.ok(users.update(id, request));
    }

    @PostMapping("/{id}/password")
    public ApiResponse<Void> password(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
        users.resetPassword(id, request);
        return new ApiResponse<>(true, "Đã đặt lại mật khẩu và thu hồi các phiên đăng nhập", null);
    }
}
