package com.knowledge.app.service.admin;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.response.PageResponse;
import com.knowledge.app.common.util.JdbcUtils;
import com.knowledge.app.common.util.TextUtils;
import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.model.dto.response.admin.AdminProOrderItem;
import com.knowledge.app.model.dto.response.admin.ProStats;
import com.knowledge.app.model.enums.ProPlan;

/**
 * Admin xem đơn Pro và doanh thu (chỉ đọc, viết bằng SQL thuần cho gọn).
 * Cấp/hủy Pro nằm ở ProService.
 */
@Service
@Transactional(readOnly = true)
public class ProAdminService {

    private static final String SELECT = """
            SELECT o.id, o.user_id, u.username, u.display_name, o.plan, o.amount, o.status, o.txn_ref,
                   o.vnp_transaction_no, o.bank_code, o.paid_at, o.starts_at, o.ends_at, o.created_at
            FROM pro_orders o JOIN users u ON u.id = o.user_id""";

    private final JdbcTemplate jdbcTemplate;

    public ProAdminService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Danh sách đơn, mới nhất trước.
     *
     * @param status  lọc trạng thái (rỗng = tất cả)
     * @param keyword tìm theo tên đăng nhập, tên hiển thị, mã đơn, mã giao dịch VNPAY
     * @param userId  chỉ lấy đơn của một người (null = mọi người)
     */
    public PageResponse<AdminProOrderItem> orders(String status, String keyword, Long userId, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (!status.isBlank()) {
            where.append(" AND o.status = ?");
            params.add(status);
        }
        if (userId != null) {
            where.append(" AND o.user_id = ?");
            params.add(userId);
        }
        if (!keyword.isBlank()) {
            String pattern = "%" + TextUtils.escapeLike(keyword.trim().toLowerCase(Locale.ROOT)) + "%";
            where.append(
                    " AND (LOWER(u.username) LIKE ? ESCAPE '!' OR LOWER(COALESCE(u.display_name, '')) LIKE ? ESCAPE '!'"
                            + " OR LOWER(o.txn_ref) LIKE ? ESCAPE '!' OR LOWER(COALESCE(o.vnp_transaction_no, '')) LIKE ? ESCAPE '!')");
            Collections.addAll(params, pattern, pattern, pattern, pattern);
        }
        long total = JdbcUtils.queryCount(jdbcTemplate,
                "SELECT COUNT(*) FROM pro_orders o JOIN users u ON u.id = o.user_id" + where, params.toArray());

        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(size);
        pageParams.add((long) page * size);
        List<AdminProOrderItem> rows = jdbcTemplate.query(SELECT + where + " ORDER BY o.id DESC LIMIT ? OFFSET ?",
                (rs, i) -> new AdminProOrderItem(rs.getLong("id"), rs.getLong("user_id"), rs.getString("username"),
                        rs.getString("display_name"), rs.getString("plan"), label(rs.getString("plan")),
                        rs.getBigDecimal("amount"), rs.getString("status"), rs.getString("txn_ref"),
                        rs.getString("vnp_transaction_no"), rs.getString("bank_code"),
                        JdbcUtils.readTime(rs, "paid_at"), JdbcUtils.readTime(rs, "starts_at"),
                        JdbcUtils.readTime(rs, "ends_at"), JdbcUtils.readTime(rs, "created_at")),
                pageParams.toArray());
        return new PageResponse<>(rows, total, (int) Math.ceil(total / (double) size), page, size);
    }

    /** Số tài khoản Pro, doanh thu và số đơn theo trạng thái. */
    public ProStats stats() {
        LocalDateTime now = TimeUtils.now();
        LocalDateTime monthStart = now.toLocalDate().withDayOfMonth(1).atStartOfDay();
        long proUsers = JdbcUtils.queryCount(jdbcTemplate, "SELECT COUNT(*) FROM users WHERE pro_until > ?", now);
        BigDecimal total = sum("SELECT SUM(amount) FROM pro_orders WHERE status IN ('PAID', 'CANCELLED')");
        BigDecimal month = sum(
                "SELECT SUM(amount) FROM pro_orders WHERE status IN ('PAID', 'CANCELLED') AND paid_at >= ?",
                monthStart);
        long succeeded = JdbcUtils.queryCount(jdbcTemplate,
                "SELECT COUNT(*) FROM pro_orders WHERE status IN ('PAID', 'CANCELLED') AND vnp_transaction_no IS NOT NULL");
        return new ProStats(proUsers, total, month, succeeded, countStatus("PAID"), countStatus("FAILED"),
                countStatus("PENDING"), countStatus("CANCELLED"), countStatus("GRANTED"));
    }

    private long countStatus(String status) {
        return JdbcUtils.queryCount(jdbcTemplate, "SELECT COUNT(*) FROM pro_orders WHERE status = ?", status);
    }

    private BigDecimal sum(String sql, Object... params) {
        BigDecimal value = jdbcTemplate.queryForObject(sql, BigDecimal.class, params);
        return value != null ? value : BigDecimal.ZERO;
    }

    private static String label(String plan) {
        try {
            return ProPlan.valueOf(plan).getLabel();
        } catch (IllegalArgumentException e) {
            return plan;
        }
    }
}
