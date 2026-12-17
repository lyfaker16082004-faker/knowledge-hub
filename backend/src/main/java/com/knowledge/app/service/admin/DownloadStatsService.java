package com.knowledge.app.service.admin;

import java.sql.Timestamp;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.util.JdbcUtils;
import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.model.dto.response.admin.TopDownloadItem;

/** Thống kê lượt tải cho admin, đọc từ bảng document_downloads (mỗi lần tải là một dòng). */
@Service
@Transactional(readOnly = true)
public class DownloadStatsService {

    private final JdbcTemplate jdbcTemplate;

    public DownloadStatsService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Tài liệu được tải nhiều nhất.
     *
     * @param days 7 = tuần qua, 30 = tháng qua, 0 = từ trước tới nay
     */
    public List<TopDownloadItem> top(int days, int limit) {
        Timestamp since = Timestamp
                .valueOf(days > 0 ? TimeUtils.now().minusDays(days) : TimeUtils.now().minusYears(100));
        return jdbcTemplate.query("""
                SELECT d.id, d.title, d.access_type, c.name AS category,
                       COUNT(*) AS downloads, COUNT(DISTINCT dd.user_id) AS unique_users
                FROM document_downloads dd
                JOIN documents d ON d.id = dd.document_id
                LEFT JOIN categories c ON c.id = d.category_id
                WHERE dd.created_at >= ? AND d.status <> 'DELETED'
                GROUP BY d.id, d.title, d.access_type, c.name
                ORDER BY downloads DESC, d.id DESC
                LIMIT ?""",
                (rs, i) -> new TopDownloadItem(rs.getLong("id"), rs.getString("title"), rs.getString("category"),
                        rs.getString("access_type"), rs.getLong("downloads"), rs.getLong("unique_users")),
                since, limit);
    }

    /** Tổng lượt tải trong khoảng thời gian. */
    public long total(int days) {
        Timestamp since = Timestamp
                .valueOf(days > 0 ? TimeUtils.now().minusDays(days) : TimeUtils.now().minusYears(100));
        return JdbcUtils.queryCount(jdbcTemplate, "SELECT COUNT(*) FROM document_downloads WHERE created_at >= ?",
                since);
    }
}
