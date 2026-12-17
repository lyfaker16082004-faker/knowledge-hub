package com.knowledge.app.controller.user;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.model.dto.request.pro.BuyProRequest;
import com.knowledge.app.model.dto.response.pro.PaymentLinkResponse;
import com.knowledge.app.model.dto.response.pro.ProOrderResponse;
import com.knowledge.app.model.dto.response.pro.ProPlanResponse;
import com.knowledge.app.security.user.AccountPrincipal;
import com.knowledge.app.service.user.ProService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * API tài khoản Pro (bảng giá, mua gói, lịch sử mua).
 */
@RestController
public class ProController {

    private final ProService proService;

    public ProController(ProService proService) {
        this.proService = proService;
    }

    /** GET /api/pro/plans - Bảng giá (ai cũng xem được). */
    @GetMapping("/api/pro/plans")
    public ApiResponse<List<ProPlanResponse>> plans() {
        return ApiResponse.ok(proService.plans());
    }

    /** POST /api/users/me/pro - Tạo đơn và lấy link thanh toán VNPAY. */
    @PostMapping("/api/users/me/pro")
    public ApiResponse<PaymentLinkResponse> buy(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody BuyProRequest request, HttpServletRequest http) {
        String ip = http.getRemoteAddr();
        if (ip == null || ip.contains(":")) {
            ip = "127.0.0.1"; // VNPAY cần IPv4; localhost IPv6 (::1) đổi thành 127.0.0.1
        }
        return ApiResponse.ok(proService.startPayment(principal.getId(), request.plan(), ip));
    }

    /** DELETE /api/users/me/pro - Tự hủy Pro (mất quyền tải tài liệu Pro ngay, không hoàn tiền). */
    @DeleteMapping("/api/users/me/pro")
    public ApiResponse<Void> cancel(@AuthenticationPrincipal AccountPrincipal principal) {
        proService.cancel(principal.getId());
        return new ApiResponse<>(true, "Đã hủy Pro", null);
    }

    /** GET /api/users/me/pro/orders - Lịch sử mua Pro của tôi. */
    @GetMapping("/api/users/me/pro/orders")
    public ApiResponse<List<ProOrderResponse>> orders(@AuthenticationPrincipal AccountPrincipal principal) {
        return ApiResponse.ok(proService.orders(principal.getId()));
    }
}
