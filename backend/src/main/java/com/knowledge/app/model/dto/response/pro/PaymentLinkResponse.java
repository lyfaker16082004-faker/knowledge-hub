package com.knowledge.app.model.dto.response.pro;

/** Link trang thanh toán VNPAY; frontend chuyển trình duyệt sang link này. */
public record PaymentLinkResponse(Long orderId, String paymentUrl) {
}
