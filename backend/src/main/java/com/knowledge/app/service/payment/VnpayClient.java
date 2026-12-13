package com.knowledge.app.service.payment;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.knowledge.app.common.exception.ApiException;

/**
 * Làm việc với cổng thanh toán VNPAY (phiên bản 2.1.0).
 *
 * 1. createPaymentUrl: tạo link thanh toán, có chữ ký vnp_SecureHash (HMAC-SHA512 bằng hash-secret).
 * 2. isValidSignature: khi VNPAY trả kết quả về, tính lại chữ ký để chắc chắn dữ liệu do VNPAY gửi, không bị sửa.
 *
 * Cách ký: sắp xếp tham số theo tên (A-Z), nối "ten=giatri" bằng "&" (giá trị đã URL-encode), rồi HMAC-SHA512.
 */
@Component
public class VnpayClient {

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VNP_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final String tmnCode;
    private final String hashSecret;
    private final String payUrl;
    private final String returnUrl;

    public VnpayClient(@Value("${app.vnpay.tmn-code}") String tmnCode,
            @Value("${app.vnpay.hash-secret}") String hashSecret,
            @Value("${app.vnpay.pay-url}") String payUrl,
            @Value("${app.vnpay.return-url}") String returnUrl) {
        this.tmnCode = tmnCode;
        this.hashSecret = hashSecret;
        this.payUrl = payUrl;
        this.returnUrl = returnUrl;
    }

    /**
     * Tạo link chuyển người dùng sang trang thanh toán VNPAY.
     *
     * @param txnRef    mã đơn của mình (duy nhất)
     * @param amount    số tiền VNĐ (VNPAY yêu cầu nhân 100)
     * @param orderInfo nội dung thanh toán (không dấu)
     * @param ipAddress IP của người mua
     */
    public String createPaymentUrl(String txnRef, BigDecimal amount, String orderInfo, String ipAddress) {
        if (tmnCode.isBlank() || hashSecret.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Chưa cấu hình VNPAY (app.vnpay.tmn-code / app.vnpay.hash-secret)");
        }
        ZonedDateTime now = ZonedDateTime.now(VIETNAM);

        Map<String, String> params = new TreeMap<>(); // TreeMap tự sắp xếp theo tên
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", tmnCode);
        params.put("vnp_Amount", amount.multiply(BigDecimal.valueOf(100)).toBigInteger().toString());
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", txnRef);
        params.put("vnp_OrderInfo", orderInfo);
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", returnUrl);
        params.put("vnp_IpAddr", ipAddress);
        params.put("vnp_CreateDate", now.format(VNP_TIME));
        params.put("vnp_ExpireDate", now.plusMinutes(15).format(VNP_TIME));

        String query = join(params);
        return payUrl + "?" + query + "&vnp_SecureHash=" + hmacSha512(query);
    }

    /** Kiểm tra chữ ký của dữ liệu VNPAY gửi về (trang return hoặc IPN). */
    public boolean isValidSignature(Map<String, String> received) {
        String signature = received.get("vnp_SecureHash");
        if (signature == null) {
            return false;
        }
        Map<String, String> params = new TreeMap<>();
        for (Map.Entry<String, String> entry : received.entrySet()) {
            String name = entry.getKey();
            boolean isHashField = name.equals("vnp_SecureHash") || name.equals("vnp_SecureHashType");
            if (name.startsWith("vnp_") && !isHashField && entry.getValue() != null && !entry.getValue().isEmpty()) {
                params.put(name, entry.getValue());
            }
        }
        return hmacSha512(join(params)).equalsIgnoreCase(signature);
    }

    /** Nối các tham số đã sắp xếp: a=1&b=2 (giá trị URL-encode). */
    private static String join(Map<String, String> sortedParams) {
        StringBuilder result = new StringBuilder();
        for (Map.Entry<String, String> entry : sortedParams.entrySet()) {
            if (result.length() > 0) {
                result.append('&');
            }
            result.append(URLEncoder.encode(entry.getKey(), StandardCharsets.US_ASCII))
                    .append('=')
                    .append(URLEncoder.encode(entry.getValue(), StandardCharsets.US_ASCII));
        }
        return result.toString();
    }

    private String hmacSha512(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(hashSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            byte[] bytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : bytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Không tạo được chữ ký VNPAY", e);
        }
    }
}
