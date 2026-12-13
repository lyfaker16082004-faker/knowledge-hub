package com.knowledge.app.service.admin;

import java.sql.Timestamp;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.util.JdbcUtils;
import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.model.dto.response.admin.TopViewItem;

/** Thống kê lượt xem cho admin, đọc từ bảng document_views (mỗi lượt xem là một dòng). */
@Service
@Transactional(readOnly = true)
public class ViewStatsService {

    private final JdbcTemplate jdbcTemplate;

    public ViewStatsService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Tài liệu được xem nhiều nhất. Người xem khác nhau: người đã đăng nhập tính theo viewer_id,
     * khách tính theo visitor_hash.
     *
     * @param days 7 = tuần qua, 30 = tháng qua, 0 = từ trước tới nay
     */
    public List<TopViewItem> top(int days, int limit) {
        return jdbcTemplate.query("""
                SELECT d.id, d.title, d.access_type, c.name AS category, COUNT(*) AS views,
                       COUNT(DISTINCT COALESCE(CONCAT('u', v.viewer_id), v.visitor_hash)) AS unique_viewers
                FROM document_views v
                JOIN documents d ON d.id = v.document_id
                LEFT JOIN categories c ON c.id = d.category_id
                WHERE v.viewed_at >= ? AND d.status <> 'DELETED'
                GROUP BY d.id, d.title, d.access_type, c.name
                ORDER BY views DESC, d.id DESC
                LIMIT ?""",
                (rs, i) -> new TopViewItem(rs.getLong("id"), rs.getString("title"), rs.getString("category"),
                        rs.getString("access_type"), rs.getLong("views"), rs.getLong("unique_viewers")),
                since(days), limit);
    }

    /** Tổng lượt xem trong khoảng thời gian. */
    public long total(int days) {
        return JdbcUtils.queryCount(jdbcTemplate, "SELECT COUNT(*) FROM document_views WHERE viewed_at >= ?",
                since(days));
    }

    private static Timestamp since(int days) {
        return Timestamp.valueOf(days > 0 ? TimeUtils.now().minusDays(days) : TimeUtils.now().minusYears(100));
    }
}
