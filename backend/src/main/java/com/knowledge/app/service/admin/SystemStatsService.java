package com.knowledge.app.service.admin;

import java.sql.Timestamp;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.knowledge.app.common.util.JdbcUtils;
import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.model.dto.response.admin.TopDownloadItem;

/**
 * Thống kê hệ thống cho Admin Dashboard (Sprint 5 - US5.3):
 * tổng số User, bài đăng mới theo tháng và Top 10 tài liệu được tải nhiều nhất trong tháng.
 */
@Service
public class SystemStatsService {

    public record Totals(long users, long lockedUsers, long posts, long documents, long downloads,
            long pendingReports) {
    }

    public record ThisMonth(String month, long newUsers, long newPosts, long newDocuments, long downloads) {
    }

    /** Một cột trên biểu đồ (1 tháng). */
    public record MonthPoint(String month, long newUsers, long newPosts, long downloads) {
    }

    public record Overview(Totals totals, ThisMonth thisMonth, List<MonthPoint> series,
            List<TopDownloadItem> topDocuments) {
    }

    private final JdbcTemplate jdbc;

    public SystemStatsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Overview overview(int months) {
        YearMonth current = YearMonth.from(TimeUtils.now());
        YearMonth first = current.minusMonths(months - 1L);
        Timestamp since = Timestamp.valueOf(first.atDay(1).atStartOfDay());
        Timestamp monthStart = Timestamp.valueOf(current.atDay(1).atStartOfDay());

        Totals totals = new Totals(
                count("SELECT COUNT(*) FROM users WHERE status <> 'DELETED'"),
                count("SELECT COUNT(*) FROM users WHERE status = 'LOCKED'"),
                count("SELECT COUNT(*) FROM posts WHERE status = 'PUBLISHED'"),
                count("SELECT COUNT(*) FROM documents WHERE status = 'PUBLISHED'"),
                count("SELECT COUNT(*) FROM document_downloads"),
                count("SELECT COUNT(*) FROM (SELECT 1 FROM reports WHERE status = 'PENDING' GROUP BY target_type, target_id) x"));

        ThisMonth thisMonth = new ThisMonth(current.toString(),
                count("SELECT COUNT(*) FROM users WHERE status <> 'DELETED' AND created_at >= ?", monthStart),
                count("SELECT COUNT(*) FROM posts WHERE status <> 'ARCHIVED' AND created_at >= ?", monthStart),
                count("SELECT COUNT(*) FROM documents WHERE status <> 'DELETED' AND created_at >= ?", monthStart),
                count("SELECT COUNT(*) FROM document_downloads WHERE created_at >= ?", monthStart));

        Map<String, Long> users = byMonth("users", "status <> 'DELETED'", since);
        Map<String, Long> posts = byMonth("posts", "status <> 'ARCHIVED'", since);
        Map<String, Long> downloads = byMonth("document_downloads", "1 = 1", since);
        List<MonthPoint> series = new ArrayList<>();
        for (YearMonth m = first; !m.isAfter(current); m = m.plusMonths(1)) {
            String key = m.toString();
            series.add(new MonthPoint(key, users.getOrDefault(key, 0L), posts.getOrDefault(key, 0L),
                    downloads.getOrDefault(key, 0L)));
        }
        return new Overview(totals, thisMonth, series, topThisMonth(monthStart, 10));
    }

    /** Top tài liệu được tải nhiều nhất kể từ đầu tháng này. */
    private List<TopDownloadItem> topThisMonth(Timestamp monthStart, int limit) {
        return jdbc.query("""
                SELECT d.id, d.title, d.access_type, c.name AS category,
                       COUNT(*) AS downloads, COUNT(DISTINCT dd.user_id) AS unique_users
                FROM document_downloads dd
                JOIN documents d ON d.id = dd.document_id
                LEFT JOIN categories c ON c.id = d.category_id
                WHERE dd.created_at >= ? AND d.status <> 'DELETED'
                GROUP BY d.id, d.title, d.access_type, c.name
                ORDER BY downloads DESC, unique_users DESC, d.id DESC
                LIMIT ?""",
                (rs, i) -> new TopDownloadItem(rs.getLong("id"), rs.getString("title"), rs.getString("category"),
                        rs.getString("access_type"), rs.getLong("downloads"), rs.getLong("unique_users")),
                monthStart, limit);
    }

    private Map<String, Long> byMonth(String table, String condition, Timestamp since) {
        Map<String, Long> result = new HashMap<>();
        jdbc.query("SELECT DATE_FORMAT(created_at, '%Y-%m') AS m, COUNT(*) AS n FROM " + table + " WHERE "
                + condition + " AND created_at >= ? GROUP BY m", rs -> {
                    result.put(rs.getString("m"), rs.getLong("n"));
                }, since);
        return result;
    }

    private long count(String sql, Object... params) {
        return JdbcUtils.queryCount(jdbc, sql, params);
    }

}
