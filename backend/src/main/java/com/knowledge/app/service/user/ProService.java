package com.knowledge.app.service.user;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.model.dto.response.pro.PaymentLinkResponse;
import com.knowledge.app.model.dto.response.pro.ProOrderResponse;
import com.knowledge.app.model.dto.response.pro.ProPlanResponse;
import com.knowledge.app.model.entity.ProOrder;
import com.knowledge.app.model.entity.User;
import com.knowledge.app.model.enums.ProPlan;
import com.knowledge.app.repository.ProOrderRepository;
import com.knowledge.app.repository.UserRepository;
import com.knowledge.app.service.payment.VnpayClient;

/**
 * Tài khoản Pro: bảng giá, mua gói qua VNPAY, lịch sử mua.
 *
 * - Tài khoản thường tải được tài liệu FREE; tài khoản Pro tải được cả tài liệu PRO.
 * - Hạn Pro lưu ở users.pro_until; mỗi lần mua lưu một dòng pro_orders.
 *
 * Luồng mua:
 *   1. startPayment: tạo đơn PENDING + link VNPAY -> frontend chuyển sang trang VNPAY.
 *   2. Người dùng thanh toán, VNPAY gọi về (return URL và IPN) -> confirm.
 *   3. confirm: kiểm tra chữ ký, số tiền, mã kết quả -> đơn PAID và cộng hạn Pro (hoặc FAILED).
 */
@Service
@Transactional(readOnly = true)
public class ProService {

    /** Kết quả xử lý dữ liệu VNPAY gửi về. code theo chuẩn IPN của VNPAY. */
    public record ConfirmResult(String code, String message, ProOrder order) {
        public boolean paid() {
            return order != null && "PAID".equals(order.getStatus());
        }
    }

    private final UserRepository userRepository;
    private final ProOrderRepository proOrderRepository;
    private final VnpayClient vnpayClient;

    public ProService(UserRepository userRepository, ProOrderRepository proOrderRepository, VnpayClient vnpayClient) {
        this.userRepository = userRepository;
        this.proOrderRepository = proOrderRepository;
        this.vnpayClient = vnpayClient;
    }

    /** Bảng giá các gói Pro. */
    public List<ProPlanResponse> plans() {
        List<ProPlanResponse> result = new ArrayList<>();
        for (ProPlan plan : ProPlan.values()) {
            result.add(new ProPlanResponse(plan.name(), plan.getLabel(), plan.getMonths(), plan.getPrice()));
        }
        return result;
    }

    /** Bước 1: tạo đơn chờ thanh toán và link sang VNPAY. */
    @Transactional
    public PaymentLinkResponse startPayment(Long userId, String planCode, String ipAddress) {
        ProPlan plan = ProPlan.valueOf(planCode);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản"));

        ProOrder order = new ProOrder();
        order.setUser(user);
        order.setPlan(plan.name());
        order.setAmount(plan.getPrice());
        order.setStatus("PENDING");
        // Mã đơn gửi VNPAY: chỉ gồm chữ và số, không trùng
        order.setTxnRef(UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        proOrderRepository.save(order);

        String info = "Thanh toan " + (plan == ProPlan.YEARLY ? "goi Pro 1 nam" : "goi Pro 1 thang")
                + " - don " + order.getTxnRef();
        String url = vnpayClient.createPaymentUrl(order.getTxnRef(), plan.getPrice(), info, ipAddress);
        return new PaymentLinkResponse(order.getId(), url);
    }

    /**
     * Bước 3: xử lý dữ liệu VNPAY gửi về. Gọi nhiều lần vẫn an toàn (đơn đã xử lý thì bỏ qua).
     */
    @Transactional
    public ConfirmResult confirm(Map<String, String> params) {
        if (!vnpayClient.isValidSignature(params)) {
            return new ConfirmResult("97", "Invalid signature", null);
        }
        ProOrder order = proOrderRepository.findByTxnRef(params.getOrDefault("vnp_TxnRef", "")).orElse(null);
        if (order == null) {
            return new ConfirmResult("01", "Order not found", null);
        }
        String expectedAmount = order.getAmount().multiply(BigDecimal.valueOf(100)).toBigInteger().toString();
        if (!expectedAmount.equals(params.get("vnp_Amount"))) {
            return new ConfirmResult("04", "Invalid amount", order);
        }
        if (!"PENDING".equals(order.getStatus())) {
            return new ConfirmResult("02", "Order already confirmed", order);
        }

        boolean success = "00".equals(params.get("vnp_ResponseCode"))
                && "00".equals(params.get("vnp_TransactionStatus"));
        order.setVnpTransactionNo(params.get("vnp_TransactionNo"));
        order.setBankCode(params.get("vnp_BankCode"));
        if (success) {
            User user = order.getUser();
            // Đang Pro thì cộng tiếp từ hạn cũ, chưa Pro (hoặc đã hết hạn) thì tính từ bây giờ
            LocalDateTime start = user.isPro() ? user.getProUntil() : TimeUtils.now();
            LocalDateTime end = start.plusMonths(ProPlan.valueOf(order.getPlan()).getMonths());
            order.setStatus("PAID");
            order.setPaidAt(TimeUtils.now());
            order.setStartsAt(start);
            order.setEndsAt(end);
            user.setProUntil(end);
        } else {
            order.setStatus("FAILED");
        }
        proOrderRepository.saveAndFlush(order);
        return new ConfirmResult("00", "Confirm Success", order);
    }

    /**
     * Hủy Pro ngay (người dùng tự hủy hoặc admin hủy). Môi trường sandbox nên không hoàn tiền.
     * Các đơn PAID còn hạn chuyển sang CANCELLED để lịch sử thể hiện đúng.
     */
    @Transactional
    public void cancel(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản"));
        if (!user.isPro()) {
            throw new ApiException(HttpStatus.CONFLICT, "Tài khoản này không phải Pro");
        }
        LocalDateTime now = TimeUtils.now();
        for (ProOrder order : proOrderRepository.findByUserIdOrderByIdDesc(userId)) {
            boolean active = "PAID".equals(order.getStatus()) || "GRANTED".equals(order.getStatus());
            if (active && order.getEndsAt() != null && order.getEndsAt().isAfter(now)) {
                order.setStatus("CANCELLED");
            }
        }
        user.setProUntil(null);
        userRepository.saveAndFlush(user);
    }

    /**
     * Admin cấp hoặc gia hạn Pro thủ công (không qua VNPAY).
     * Lưu một đơn GRANTED giá 0đ để lịch sử vẫn thấy được ai được cấp, cấp bao lâu.
     */
    @Transactional
    public void grant(Long userId, String planCode) {
        ProPlan plan = ProPlan.valueOf(planCode);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản"));
        if ("DELETED".equals(user.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Tài khoản đã bị xóa, không thể cấp Pro");
        }
        LocalDateTime now = TimeUtils.now();
        LocalDateTime start = user.isPro() ? user.getProUntil() : now;
        LocalDateTime end = start.plusMonths(plan.getMonths());

        ProOrder order = new ProOrder();
        order.setUser(user);
        order.setPlan(plan.name());
        order.setAmount(BigDecimal.ZERO);
        order.setStatus("GRANTED");
        order.setTxnRef("ADMIN" + UUID.randomUUID().toString().replace("-", "").substring(0, 15));
        order.setPaidAt(now);
        order.setStartsAt(start);
        order.setEndsAt(end);
        proOrderRepository.save(order);

        user.setProUntil(end);
        userRepository.saveAndFlush(user);
    }

    /** Số tài khoản Pro còn hạn. */
    public long countPro() {
        return userRepository.countByProUntilAfter(TimeUtils.now());
    }

    /** Lịch sử mua Pro của tôi, đơn mới nhất trước. */
    public List<ProOrderResponse> orders(Long userId) {
        List<ProOrderResponse> result = new ArrayList<>();
        for (ProOrder order : proOrderRepository.findByUserIdOrderByIdDesc(userId)) {
            result.add(new ProOrderResponse(order.getId(), order.getPlan(),
                    ProPlan.valueOf(order.getPlan()).getLabel(), order.getAmount(), order.getStatus(),
                    order.getPaidAt(), order.getStartsAt(), order.getEndsAt(), order.getCreatedAt()));
        }
        return result;
    }
}
