package com.knowledge.app.model.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.knowledge.app.model.entity.base.BaseEntity;

import jakarta.persistence.*;

/**
 * Bảng pro_orders: mỗi lần mua gói Pro lưu một dòng (lịch sử mua).
 * Một người dùng có nhiều đơn Pro (1 – N).
 *
 * Luồng thanh toán VNPAY:
 *   PENDING (vừa tạo, chuyển sang VNPAY) -> PAID (VNPAY báo thành công) hoặc FAILED (huỷ / lỗi).
 *   PAID -> CANCELLED khi người dùng hoặc admin hủy Pro trước khi hết hạn.
 */
@Entity
@Table(name = "pro_orders", uniqueConstraints = {
        @UniqueConstraint(name = "uk_pro_orders_txn_ref", columnNames = { "txn_ref" }) })
public class ProOrder extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "plan", nullable = false, length = 20)
    private String plan; // MONTHLY hoặc YEARLY

    /** Số tiền lúc mua (giữ lại dù sau này đổi giá gói). */
    @Column(name = "amount", nullable = false, precision = 12, scale = 0)
    private BigDecimal amount;

    @Column(name = "status", nullable = false, length = 20)
    private String status; // PENDING, PAID, FAILED, CANCELLED (Pro bị hủy trước hạn), GRANTED (admin cấp, 0đ)

    /** Mã đơn gửi sang VNPAY (vnp_TxnRef). */
    @Column(name = "txn_ref", nullable = false, length = 40)
    private String txnRef;

    /** Mã giao dịch phía VNPAY và ngân hàng (có sau khi thanh toán). */
    @Column(name = "vnp_transaction_no", length = 30)
    private String vnpTransactionNo;

    @Column(name = "bank_code", length = 20)
    private String bankCode;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    /** Khoảng thời gian Pro mà đơn này mua (chỉ có khi PAID). */
    @Column(name = "starts_at")
    private LocalDateTime startsAt;

    @Column(name = "ends_at")
    private LocalDateTime endsAt;

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getTxnRef() {
        return txnRef;
    }

    public void setTxnRef(String txnRef) {
        this.txnRef = txnRef;
    }

    public String getVnpTransactionNo() {
        return vnpTransactionNo;
    }

    public void setVnpTransactionNo(String vnpTransactionNo) {
        this.vnpTransactionNo = vnpTransactionNo;
    }

    public String getBankCode() {
        return bankCode;
    }

    public void setBankCode(String bankCode) {
        this.bankCode = bankCode;
    }

    public LocalDateTime getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(LocalDateTime paidAt) {
        this.paidAt = paidAt;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getPlan() {
        return plan;
    }

    public void setPlan(String plan) {
        this.plan = plan;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDateTime getStartsAt() {
        return startsAt;
    }

    public void setStartsAt(LocalDateTime startsAt) {
        this.startsAt = startsAt;
    }

    public LocalDateTime getEndsAt() {
        return endsAt;
    }

    public void setEndsAt(LocalDateTime endsAt) {
        this.endsAt = endsAt;
    }
}
