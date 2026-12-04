package com.knowledge.app.controller.payment;

import java.net.URI;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.service.user.ProService;

/**
 * Hai địa chỉ VNPAY gọi về sau khi thanh toán (không cần đăng nhập, an toàn nhờ kiểm tra chữ ký):
 *
 * - return: VNPAY chuyển TRÌNH DUYỆT của người dùng về đây -> xử lý rồi chuyển tiếp sang trang #pro.
 * - ipn: máy chủ VNPAY gọi thẳng (cần địa chỉ public, chạy localhost thì VNPAY không gọi tới được,
 *   khi đó trang return đảm nhận việc xác nhận đơn).
 */
@RestController
public class VnpayController {

    private final ProService proService;
    private final String frontendUrl;

    public VnpayController(ProService proService, @Value("${app.frontend-url}") String frontendUrl) {
        this.proService = proService;
        this.frontendUrl = frontendUrl;
    }

    /** GET /api/payments/vnpay/return - Trình duyệt quay về từ VNPAY. */
    @GetMapping("/api/payments/vnpay/return")
    public ResponseEntity<Void> paymentReturn(@RequestParam Map<String, String> params) {
        ProService.ConfirmResult result = proService.confirm(params);
        String status;
        if (result.order() == null || "97".equals(result.code()) || "04".equals(result.code())) {
            status = "invalid";
        } else {
            status = result.paid() ? "success" : "failed";
        }
        String target = frontendUrl + "/#pro?payment=" + status;
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(target)).build();
    }

    /** GET /api/payments/vnpay/ipn - Máy chủ VNPAY báo kết quả (trả JSON theo chuẩn VNPAY). */
    @GetMapping("/api/payments/vnpay/ipn")
    public Map<String, String> ipn(@RequestParam Map<String, String> params) {
        ProService.ConfirmResult result = proService.confirm(params);
        return Map.of("RspCode", result.code(), "Message", result.message());
    }
}
