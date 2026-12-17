package com.knowledge.app.service.admin;

import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.model.dto.response.admin.DashboardStats;
import com.knowledge.app.model.dto.response.admin.DashboardStats.Point;

/** Gom số liệu theo ngày / tháng / chủ đề / trường để vẽ biểu đồ ở trang Tổng quan. */
@Service
@Transactional(readOnly = true)
public class DashboardStatsService {

    private final JdbcTemplate jdbcTemplate;

    public DashboardStatsService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** @param days số ngày gần nhất (tính cả hôm nay) */
    public DashboardStats stats(int days) {
        LocalDate today = TimeUtils.now().toLocalDate();
        LocalDate from = today.minusDays(days - 1L);
        List<String> labels = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
            labels.add(d.toString());
        }
        return new DashboardStats(labels,
                daily("users", "", from, labels),
                daily("documents", "AND status <> 'DELETED'", from, labels),
                daily("posts", "", from, labels),
                daily("document_downloads", "", from, labels),
                daily("document_views", "", from, labels),
                revenue(today),
                points("""
                        SELECT c.name, COUNT(d.id) FROM categories c
                        LEFT JOIN documents d ON d.category_id = c.id AND d.status = 'PUBLISHED'
                        WHERE c.active = 1
                        GROUP BY c.id, c.name, c.sort_order
                        ORDER BY COUNT(d.id) DESC, c.sort_order""", 9),
                points("""
                        SELECT i.name, COUNT(*) FROM users u JOIN institutions i ON i.id = u.institution_id
                        WHERE i.pending = 0
                        GROUP BY i.id, i.name ORDER BY COUNT(*) DESC, i.name""", 6),
                viewSources(from));
    }

    /** Đếm số dòng mỗi ngày của một bảng (theo created_at), ngày không có dữ liệu = 0. */
    private List<Long> daily(String table, String extraWhere, LocalDate from, List<String> labels) {
        Map<String, Long> byDay = new HashMap<>();
        jdbcTemplate.query("SELECT DATE(created_at) d, COUNT(*) n FROM " + table
                + " WHERE created_at >= ? " + extraWhere + " GROUP BY DATE(created_at)",
                rs -> {
                    byDay.put(rs.getDate("d").toLocalDate().toString(), rs.getLong("n"));
                }, Date.valueOf(from));
        return labels.stream().map(day -> byDay.getOrDefault(day, 0L)).toList();
    }

    /** Doanh thu Pro 6 tháng gần nhất, tính giống trang Đơn Pro (đơn đã thanh toán, kể cả đơn bị hủy sau đó). */
    private List<Point> revenue(LocalDate today) {
        YearMonth first = YearMonth.from(today).minusMonths(5);
        Map<String, Long> byMonth = new HashMap<>();
        jdbcTemplate.query("""
                SELECT DATE_FORMAT(paid_at, '%Y-%m') m, SUM(amount) s FROM pro_orders
                WHERE status IN ('PAID', 'CANCELLED') AND paid_at >= ? GROUP BY m""",
                rs -> {
                    byMonth.put(rs.getString("m"), rs.getLong("s"));
                }, Date.valueOf(first.atDay(1)));
        List<Point> result = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String month = first.plusMonths(i).toString();
            result.add(new Point(month, byMonth.getOrDefault(month, 0L)));
        }
        return result;
    }

    /** Lượt xem theo nguồn vào trang từ ngày `from`. */
    private List<Point> viewSources(LocalDate from) {
        return jdbcTemplate.query("""
                SELECT source, COUNT(*) FROM document_views WHERE created_at >= ?
                GROUP BY source ORDER BY COUNT(*) DESC""",
                (rs, i) -> new Point(rs.getString(1), rs.getLong(2)), Date.valueOf(from));
    }

    private List<Point> points(String sql, int limit) {
        return jdbcTemplate.query(sql + " LIMIT " + limit, (rs, i) -> new Point(rs.getString(1), rs.getLong(2)));
    }
}
