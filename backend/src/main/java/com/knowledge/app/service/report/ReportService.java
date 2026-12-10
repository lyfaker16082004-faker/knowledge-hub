package com.knowledge.app.service.report;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.common.response.PageResponse;
import com.knowledge.app.common.util.JdbcUtils;
import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.model.entity.Document;
import com.knowledge.app.model.entity.Report;
import com.knowledge.app.model.entity.User;
import com.knowledge.app.model.enums.ReportStatus;
import com.knowledge.app.model.enums.UserStatus;
import com.knowledge.app.repository.DocumentRepository;
import com.knowledge.app.repository.ReportRepository;
import com.knowledge.app.repository.UserRepository;
import com.knowledge.app.service.admin.CommunityModerationService;
import com.knowledge.app.service.document.DocumentService;

/**
 * Báo cáo vi phạm (US5.2) và kiểm duyệt nội dung bị báo cáo (US5.4).
 *
 * Người dùng báo cáo bài viết / bình luận / tài liệu. Admin xem danh sách (gộp theo nội dung),
 * rồi chọn: ẩn nội dung, khoá tài khoản tác giả (status LOCKED), cả hai, hoặc bỏ qua.
 */
@Service
public class ReportService {

    public static final Set<String> TARGET_TYPES = Set.of("POST", "COMMENT", "DOCUMENT");
    public static final Set<String> REASONS = Set.of("SPAM", "FALSE_INFO", "INAPPROPRIATE", "COPYRIGHT", "OTHER");
    public static final Set<String> ACTIONS = Set.of("HIDE", "LOCK_AUTHOR", "HIDE_AND_LOCK", "DISMISS");

    /** Nội dung bị báo cáo (đọc từ bảng gốc để admin biết đang xử lý cái gì). */
    public record ReportTarget(String type, Long id, String title, String excerpt, String status, Long postId,
            Long authorId, String authorUsername, String authorDisplayName, String authorStatus) {
    }

    /** Một lượt báo cáo của một người. */
    public record ReportEntry(Long id, String reporter, String reason, String detail, LocalDateTime createdAt) {
    }

    /** Các báo cáo của cùng một nội dung, gộp lại thành một dòng. */
    public record ReportGroup(ReportTarget target, long reportCount, List<String> reasons, String status,
            String resolution, String adminNote, LocalDateTime lastReportedAt, LocalDateTime handledAt,
            List<ReportEntry> entries) {
    }

    /** Kết quả xử lý trả cho admin. */
    public record HandleResult(int reports, boolean hidden, boolean locked, String message) {
    }

    private final JdbcTemplate jdbc;
    private final ReportRepository reports;
    private final UserRepository users;
    private final DocumentRepository documents;
    private final CommunityModerationService moderation;
    private final DocumentService documentService;

    public ReportService(JdbcTemplate jdbc, ReportRepository reports, UserRepository users,
            DocumentRepository documents, CommunityModerationService moderation, DocumentService documentService) {
        this.jdbc = jdbc;
        this.reports = reports;
        this.users = users;
        this.documents = documents;
        this.moderation = moderation;
        this.documentService = documentService;
    }

    // =========================================================
    // NGƯỜI DÙNG GỬI BÁO CÁO
    // =========================================================

    @Transactional
    public void create(Long reporterId, String type, Long targetId, String reason, String detail) {
        if (!TARGET_TYPES.contains(type) || !REASONS.contains(reason)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Loại nội dung hoặc lý do báo cáo không hợp lệ");
        }
        ReportTarget target = findTarget(type, targetId);
        if (target == null || !isVisible(target)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy nội dung cần báo cáo");
        }
        if (reporterId.equals(target.authorId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bạn không thể báo cáo nội dung của chính mình");
        }
        if (reports.existsByReporterIdAndTargetTypeAndTargetIdAndStatus(reporterId, type, targetId,
                ReportStatus.PENDING.name())) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Bạn đã báo cáo nội dung này rồi. Ban quản trị đang xem xét.");
        }
        Report report = new Report();
        report.setReporter(users.getReferenceById(reporterId));
        report.setTargetType(type);
        report.setTargetId(targetId);
        report.setReason(reason);
        report.setDetail(detail == null || detail.isBlank() ? null : detail.strip());
        report.setStatus(ReportStatus.PENDING.name());
        reports.save(report);
    }

    // =========================================================
    // ADMIN: DANH SÁCH BÁO CÁO
    // =========================================================

    public long pendingTargets() {
        return JdbcUtils.queryCount(jdbc,
                "SELECT COUNT(*) FROM (SELECT 1 FROM reports WHERE status = 'PENDING' GROUP BY target_type, target_id) x");
    }

    public PageResponse<ReportGroup> list(String status, String type, int page, int size) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE r.status = ?");
        params.add(status);
        if (!type.isEmpty()) {
            where.append(" AND r.target_type = ?");
            params.add(type);
        }
        long total = JdbcUtils.queryCount(jdbc, "SELECT COUNT(*) FROM (SELECT 1 FROM reports r" + where
                + " GROUP BY r.target_type, r.target_id) x", params.toArray());

        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(size);
        pageParams.add(page * size);
        List<java.util.Map<String, Object>> raw = jdbc.queryForList("""
                SELECT r.target_type, r.target_id, COUNT(*) AS cnt, GROUP_CONCAT(DISTINCT r.reason) AS reasons,
                       MAX(r.created_at) AS last_at, MAX(r.handled_at) AS handled_at,
                       MAX(r.resolution) AS resolution, MAX(r.admin_note) AS admin_note
                FROM reports r""" + where + """
                 GROUP BY r.target_type, r.target_id
                ORDER BY cnt DESC, last_at DESC
                LIMIT ? OFFSET ?""", pageParams.toArray());

        List<ReportGroup> rows = new ArrayList<>();
        for (java.util.Map<String, Object> row : raw) {
            String targetType = (String) row.get("target_type");
            long targetId = ((Number) row.get("target_id")).longValue();
            ReportTarget target = findTarget(targetType, targetId);
            if (target == null) {
                target = new ReportTarget(targetType, targetId, "(Nội dung đã bị xoá)", null, "DELETED", null, null,
                        null, null, null);
            }
            rows.add(new ReportGroup(target, ((Number) row.get("cnt")).longValue(),
                    Arrays.asList(String.valueOf(row.get("reasons")).split(",")), status,
                    (String) row.get("resolution"), (String) row.get("admin_note"), toTime(row.get("last_at")),
                    toTime(row.get("handled_at")), entries(targetType, targetId, status)));
        }

        int totalPages = (int) Math.ceil(total / (double) size);
        return new PageResponse<>(rows, total, totalPages, page, size);
    }

    private static LocalDateTime toTime(Object value) {
        if (value instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return value instanceof LocalDateTime time ? time : null;
    }

    private List<ReportEntry> entries(String type, long targetId, String status) {
        return jdbc.query("""
                SELECT r.id, u.username, r.reason, r.detail, r.created_at
                FROM reports r JOIN users u ON u.id = r.reporter_id
                WHERE r.target_type = ? AND r.target_id = ? AND r.status = ?
                ORDER BY r.created_at DESC LIMIT 5""",
                (rs, i) -> new ReportEntry(rs.getLong("id"), rs.getString("username"), rs.getString("reason"),
                        rs.getString("detail"), JdbcUtils.readTime(rs, "created_at")),
                type, targetId, status);
    }

    // =========================================================
    // ADMIN: XỬ LÝ (US5.4)
    // =========================================================

    @Transactional
    public HandleResult handle(Long adminId, String type, Long targetId, String action, String note) {
        if (!TARGET_TYPES.contains(type) || !ACTIONS.contains(action)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thao tác không hợp lệ");
        }
        List<Report> pending = reports.findByTargetTypeAndTargetIdAndStatus(type, targetId,
                ReportStatus.PENDING.name());
        if (pending.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "Nội dung này không còn báo cáo nào chờ xử lý");
        }
        ReportTarget target = findTarget(type, targetId);
        boolean wantHide = action.equals("HIDE") || action.equals("HIDE_AND_LOCK");
        boolean wantLock = action.equals("LOCK_AUTHOR") || action.equals("HIDE_AND_LOCK");
        if (target == null && (wantHide || wantLock)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Nội dung đã bị xoá, chỉ có thể bỏ qua báo cáo");
        }

        boolean hidden = wantHide && hide(adminId, target, note);
        boolean locked = wantLock && lockAuthor(adminId, target);

        User admin = users.getReferenceById(adminId);
        LocalDateTime now = TimeUtils.now();
        String cleanNote = note == null || note.isBlank() ? null : note.strip();
        for (Report report : pending) {
            report.setStatus(action.equals("DISMISS") ? ReportStatus.DISMISSED.name() : ReportStatus.RESOLVED.name());
            report.setResolution(action);
            report.setAdminNote(cleanNote);
            report.setHandledBy(admin);
            report.setHandledAt(now);
        }
        reports.saveAll(pending);

        String message = switch (action) {
        case "DISMISS" -> "Đã bỏ qua báo cáo";
        case "HIDE" -> "Đã ẩn nội dung bị báo cáo";
        case "LOCK_AUTHOR" -> "Đã khoá tài khoản " + target.authorUsername();
        default -> "Đã ẩn nội dung và khoá tài khoản " + target.authorUsername();
        };
        return new HandleResult(pending.size(), hidden, locked, message);
    }

    /** Ẩn nội dung bằng chính các hàm kiểm duyệt sẵn có. Trả về true nếu có thay đổi. */
    private boolean hide(Long adminId, ReportTarget target, String note) {
        switch (target.type()) {
        case "POST":
            if (!"PUBLISHED".equals(target.status())) {
                return false;
            }
            moderation.setPostStatus(target.id(), "REJECTED");
            return true;
        case "COMMENT":
            if (!"VISIBLE".equals(target.status())) {
                return false;
            }
            moderation.setCommentStatus(target.id(), "HIDDEN");
            return true;
        default:
            if (!"PUBLISHED".equals(target.status())) {
                return false;
            }
            Document document = documents.findById(target.id())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tài liệu"));
            documentService.review(adminId, target.id(), "HIDE",
                    note == null || note.isBlank() ? "Ẩn do bị báo cáo vi phạm" : note, document.getVersion());
            return true;
        }
    }

    /** Khoá tài khoản tác giả: status = LOCKED và tăng authVersion để token cũ hết hiệu lực ngay. */
    private boolean lockAuthor(Long adminId, ReportTarget target) {
        if (target.authorId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Nội dung này do Ban biên tập đăng, không có tài khoản để khoá");
        }
        if (target.authorId().equals(adminId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bạn không thể tự khoá tài khoản của mình");
        }
        long isAdmin = JdbcUtils.queryCount(jdbc, """
                SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                WHERE ur.user_id = ? AND r.name = 'ADMIN'""", target.authorId());
        if (isAdmin > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Không thể khoá tài khoản quản trị viên");
        }
        User author = users.findById(target.authorId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tác giả"));
        if (UserStatus.LOCKED.is(author.getStatus())) {
            return false;
        }
        if (UserStatus.DELETED.is(author.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Tài khoản tác giả đã bị xoá");
        }
        author.setStatus(UserStatus.LOCKED.name());
        author.setAuthVersion(author.getAuthVersion() + 1); // Đăng xuất khỏi mọi thiết bị
        users.save(author);
        return true;
    }

    // =========================================================
    // ĐỌC NỘI DUNG BỊ BÁO CÁO
    // =========================================================

    private boolean isVisible(ReportTarget target) {
        return switch (target.type()) {
        case "COMMENT" -> "VISIBLE".equals(target.status());
        default -> "PUBLISHED".equals(target.status());
        };
    }

    private ReportTarget findTarget(String type, long id) {
        String sql = switch (type) {
        case "POST" -> """
                SELECT p.id, p.title, LEFT(COALESCE(p.summary, p.content), 220) AS excerpt, p.status,
                       NULL AS post_id, u.id AS author_id, u.username, u.display_name, u.status AS author_status
                FROM posts p LEFT JOIN users u ON u.id = p.author_id WHERE p.id = ?""";
        case "COMMENT" -> """
                SELECT c.id, p.title, LEFT(c.content, 220) AS excerpt, c.status,
                       c.post_id, u.id AS author_id, u.username, u.display_name, u.status AS author_status
                FROM comments c JOIN posts p ON p.id = c.post_id LEFT JOIN users u ON u.id = c.author_id
                WHERE c.id = ?""";
        default -> """
                SELECT d.id, d.title, LEFT(d.summary, 220) AS excerpt, d.status,
                       NULL AS post_id, u.id AS author_id, u.username, u.display_name, u.status AS author_status
                FROM documents d LEFT JOIN users u ON u.id = d.author_id WHERE d.id = ?""";
        };
        List<ReportTarget> rows = jdbc.query(sql, (rs, i) -> mapTarget(type, rs), id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static ReportTarget mapTarget(String type, ResultSet rs) throws SQLException {
        return new ReportTarget(type, rs.getLong("id"), rs.getString("title"), rs.getString("excerpt"),
                rs.getString("status"), JdbcUtils.readNullableLong(rs, "post_id"),
                JdbcUtils.readNullableLong(rs, "author_id"), rs.getString("username"), rs.getString("display_name"),
                rs.getString("author_status"));
    }
}
