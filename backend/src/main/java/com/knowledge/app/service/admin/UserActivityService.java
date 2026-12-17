package com.knowledge.app.service.admin;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.model.dto.response.admin.UserActivity;

/** Đếm hoạt động của một tài khoản (tài liệu, lượt tải, bài viết, theo dõi...) cho admin xem. */
@Service
@Transactional(readOnly = true)
public class UserActivityService {

    private final JdbcTemplate jdbcTemplate;

    public UserActivityService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public UserActivity of(Long userId) {
        return jdbcTemplate.queryForObject("""
                SELECT
                  (SELECT COUNT(*) FROM documents WHERE author_id = ? AND status <> 'DELETED'),
                  (SELECT COUNT(*) FROM documents WHERE author_id = ? AND status = 'PUBLISHED'),
                  (SELECT COUNT(*) FROM documents WHERE author_id = ? AND status = 'PENDING'),
                  (SELECT COUNT(*) FROM document_downloads dd JOIN documents d ON d.id = dd.document_id
                     WHERE d.author_id = ?),
                  (SELECT COUNT(*) FROM document_downloads WHERE user_id = ?),
                  (SELECT COUNT(*) FROM posts WHERE author_id = ? AND status <> 'DELETED'),
                  (SELECT COUNT(*) FROM comments WHERE author_id = ? AND status <> 'DELETED'),
                  (SELECT COUNT(*) FROM post_likes pl JOIN posts p ON p.id = pl.post_id WHERE p.author_id = ?),
                  (SELECT COUNT(*) FROM user_follows WHERE following_id = ?),
                  (SELECT COUNT(*) FROM user_follows WHERE follower_id = ?),
                  (SELECT COUNT(*) FROM document_bookmarks WHERE user_id = ?),
                  (SELECT COUNT(*) FROM bookmarks WHERE user_id = ?),
                  (SELECT COALESCE(SUM(amount), 0) FROM pro_orders
                     WHERE user_id = ? AND status IN ('PAID', 'CANCELLED'))""",
                (rs, i) -> new UserActivity(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4),
                        rs.getLong(5), rs.getLong(6), rs.getLong(7), rs.getLong(8), rs.getLong(9), rs.getLong(10),
                        rs.getLong(11), rs.getLong(12), rs.getLong(13)),
                userId, userId, userId, userId, userId, userId, userId, userId, userId, userId, userId, userId,
                userId);
    }
}
