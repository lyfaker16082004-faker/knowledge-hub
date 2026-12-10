package com.knowledge.app.service.recommendation;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.common.util.JdbcUtils;
import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.model.dto.response.document.DocumentSummary;
import com.knowledge.app.model.entity.Document;
import com.knowledge.app.model.enums.DocumentStatus;
import com.knowledge.app.model.mapper.DocumentMapper;
import com.knowledge.app.repository.DocumentRepository;

/**
 * Gợi ý cá nhân hoá (Sprint 5 - US5.1).
 *
 * - "Gợi ý dành riêng cho bạn": đọc bảng user_recommendations do script Python
 *   (recommender/recommend.py) tính từ log tải tài liệu bằng Collaborative Filtering.
 *   Nếu người dùng chưa có gợi ý (mới, chưa tải gì) thì bổ sung bằng tài liệu đang thịnh hành.
 * - "Thịnh hành tại Khoa của bạn": tài liệu được sinh viên cùng khoa tải nhiều nhất 30 ngày qua.
 */
@Service
public class RecommendationService {

    /** Một tài liệu được gợi ý, kèm lý do để hiển thị. */
    public record RecommendedDocument(DocumentSummary document, double score, int neighborCount, String source,
            String reason) {
    }

    public record PersonalRecommendations(List<RecommendedDocument> items, LocalDateTime computedAt) {
    }

    public record TrendingItem(DocumentSummary document, long downloads, long uniqueUsers) {
    }

    public record FacultyTrending(String facultyName, String institutionName, int days, List<TrendingItem> items) {
    }

    public record EngineStatus(long rows, long users, LocalDateTime computedAt, long downloadLogs,
            long activeUsers, boolean running) {
    }

    public record RebuildResult(int exitCode, String output, EngineStatus status) {
    }

    private final JdbcTemplate jdbc;
    private final DocumentRepository documents;
    private final DocumentMapper mapper;
    private final String python;
    private final String script;
    private final int timeoutSeconds;
    private final String dbUrl;
    private final String dbUser;
    private final String dbPassword;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public RecommendationService(JdbcTemplate jdbc, DocumentRepository documents, DocumentMapper mapper,
            @Value("${app.recommender.python}") String python,
            @Value("${app.recommender.script}") String script,
            @Value("${app.recommender.timeout-seconds:120}") int timeoutSeconds,
            @Value("${spring.datasource.url}") String dbUrl,
            @Value("${spring.datasource.username}") String dbUser,
            @Value("${spring.datasource.password:}") String dbPassword) {
        this.jdbc = jdbc;
        this.documents = documents;
        this.mapper = mapper;
        this.python = python;
        this.script = script;
        this.timeoutSeconds = timeoutSeconds;
        this.dbUrl = dbUrl;
        this.dbUser = dbUser;
        this.dbPassword = dbPassword;
    }

    // =========================================================
    // GỢI Ý DÀNH RIÊNG CHO BẠN
    // =========================================================

    @Transactional(readOnly = true)
    public PersonalRecommendations personal(Long userId, int limit) {
        Map<Long, Object[]> picked = new LinkedHashMap<>();
        jdbc.query("""
                SELECT r.document_id, r.score, r.neighbor_count, r.source
                FROM user_recommendations r JOIN documents d ON d.id = r.document_id
                WHERE r.user_id = ? AND d.status = 'PUBLISHED'
                ORDER BY r.score DESC, r.neighbor_count DESC LIMIT ?""", rs -> {
            picked.put(rs.getLong("document_id"),
                    new Object[] { rs.getDouble("score"), rs.getInt("neighbor_count"), rs.getString("source") });
        }, userId, limit);

        LocalDateTime computedAt = computedAt();

        // Bổ sung khi chưa đủ: tài liệu được nhiều người tải 30 ngày qua mà bạn chưa tải
        if (picked.size() < limit) {
            Set<Long> exclude = new HashSet<>(picked.keySet());
            exclude.addAll(jdbc.queryForList("SELECT DISTINCT document_id FROM document_downloads WHERE user_id = ?",
                    Long.class, userId));
            Timestamp since = Timestamp.valueOf(TimeUtils.now().minusDays(30));
            jdbc.query("""
                    SELECT d.id, COUNT(dd.id) AS n
                    FROM documents d LEFT JOIN document_downloads dd ON dd.document_id = d.id AND dd.created_at >= ?
                    WHERE d.status = 'PUBLISHED'
                    GROUP BY d.id ORDER BY n DESC, d.published_at DESC LIMIT 60""", rs -> {
                long id = rs.getLong("id");
                if (picked.size() < limit && !exclude.contains(id)) {
                    picked.put(id, new Object[] { 0.0, 0, "POPULAR" });
                }
            }, since);
        }

        List<RecommendedDocument> items = new ArrayList<>();
        Map<Long, Document> loaded = load(picked.keySet());
        for (Map.Entry<Long, Object[]> e : picked.entrySet()) {
            Document document = loaded.get(e.getKey());
            if (document == null) {
                continue;
            }
            double score = (double) e.getValue()[0];
            int neighbors = (int) e.getValue()[1];
            String source = (String) e.getValue()[2];
            items.add(new RecommendedDocument(mapper.toSummary(document), score, neighbors, source,
                    reason(source, neighbors)));
        }
        return new PersonalRecommendations(items, computedAt);
    }

    private static String reason(String source, int neighbors) {
        return switch (source) {
        case "USER_CF" -> neighbors > 1 ? neighbors + " bạn có cùng sở thích đã tải"
                : "Một bạn có cùng sở thích đã tải";
        case "ITEM_CF" -> "Thường được tải cùng tài liệu bạn đã xem";
        default -> "Đang được nhiều bạn quan tâm";
        };
    }

    // =========================================================
    // THỊNH HÀNH TẠI KHOA CỦA BẠN
    // =========================================================

    @Transactional(readOnly = true)
    public FacultyTrending facultyTrending(Long userId, int limit) {
        List<Map<String, Object>> profile = jdbc.queryForList("""
                SELECT u.faculty_id, f.name AS faculty, i.name AS institution
                FROM users u LEFT JOIN faculties f ON f.id = u.faculty_id
                LEFT JOIN institutions i ON i.id = u.institution_id WHERE u.id = ?""", userId);
        if (profile.isEmpty() || profile.get(0).get("faculty_id") == null) {
            return new FacultyTrending(null, null, 0, List.of());
        }
        Object facultyId = profile.get(0).get("faculty_id");
        String faculty = (String) profile.get(0).get("faculty");
        String institution = (String) profile.get(0).get("institution");

        int days = 30;
        List<long[]> rows = trendingRows(facultyId, Timestamp.valueOf(TimeUtils.now().minusDays(days)), limit);
        if (rows.isEmpty()) {
            days = 0; // Chưa có lượt tải gần đây -> xem từ trước tới nay
            rows = trendingRows(facultyId, Timestamp.valueOf(TimeUtils.now().minusYears(100)), limit);
        }
        Map<Long, Document> loaded = load(rows.stream().map(r -> r[0]).toList());
        List<TrendingItem> items = new ArrayList<>();
        for (long[] row : rows) {
            Document document = loaded.get(row[0]);
            if (document != null) {
                items.add(new TrendingItem(mapper.toSummary(document), row[1], row[2]));
            }
        }
        return new FacultyTrending(faculty, institution, days, items);
    }

    private List<long[]> trendingRows(Object facultyId, Timestamp since, int limit) {
        return jdbc.query("""
                SELECT dd.document_id, COUNT(*) AS n, COUNT(DISTINCT dd.user_id) AS people
                FROM document_downloads dd
                JOIN users u ON u.id = dd.user_id
                JOIN documents d ON d.id = dd.document_id
                WHERE u.faculty_id = ? AND dd.created_at >= ? AND d.status = 'PUBLISHED'
                GROUP BY dd.document_id
                ORDER BY people DESC, n DESC, dd.document_id DESC LIMIT ?""",
                (rs, i) -> new long[] { rs.getLong("document_id"), rs.getLong("n"), rs.getLong("people") },
                facultyId, since, limit);
    }

    private Map<Long, Document> load(Iterable<Long> ids) {
        Map<Long, Document> result = new LinkedHashMap<>();
        for (Document document : documents.findAllById(ids)) {
            if (DocumentStatus.PUBLISHED.is(document.getStatus())) {
                result.put(document.getId(), document);
            }
        }
        return result;
    }

    // =========================================================
    // ADMIN: TRẠNG THÁI VÀ CHẠY LẠI THUẬT TOÁN PYTHON
    // =========================================================

    private LocalDateTime computedAt() {
        List<Timestamp> at = jdbc.queryForList("SELECT MAX(created_at) FROM user_recommendations", Timestamp.class);
        return at.isEmpty() || at.get(0) == null ? null : at.get(0).toLocalDateTime();
    }

    public EngineStatus status() {
        return new EngineStatus(
                JdbcUtils.queryCount(jdbc, "SELECT COUNT(*) FROM user_recommendations"),
                JdbcUtils.queryCount(jdbc, "SELECT COUNT(DISTINCT user_id) FROM user_recommendations"),
                computedAt(),
                JdbcUtils.queryCount(jdbc, "SELECT COUNT(*) FROM document_downloads"),
                JdbcUtils.queryCount(jdbc, "SELECT COUNT(DISTINCT user_id) FROM document_downloads"),
                running.get());
    }

    /**
     * Chạy script Python để tính lại gợi ý. Lệnh và đường dẫn cố định trong cấu hình
     * (không nhận tham số từ người dùng). Thông tin kết nối DB truyền qua biến môi trường.
     */
    public RebuildResult rebuild() {
        if (!running.compareAndSet(false, true)) {
            throw new ApiException(HttpStatus.CONFLICT, "Thuật toán đang chạy, vui lòng đợi");
        }
        try {
            File scriptFile = new File(script).getAbsoluteFile();
            if (!scriptFile.isFile()) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Không tìm thấy script gợi ý: " + scriptFile + ". Kiểm tra app.recommender.script");
            }
            ProcessBuilder builder = new ProcessBuilder(python, scriptFile.getPath())
                    .directory(scriptFile.getParentFile())
                    .redirectErrorStream(true);
            builder.environment().put("KH_DB_URL", dbUrl);
            builder.environment().put("KH_DB_USER", dbUser);
            builder.environment().put("KH_DB_PASSWORD", dbPassword == null ? "" : dbPassword);
            builder.environment().put("PYTHONIOENCODING", "utf-8");

            Process process;
            try {
                process = builder.start();
            } catch (java.io.IOException e) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Không chạy được Python (" + python + "). Hãy tạo venv theo recommender/README.md");
            }
            String output;
            try {
                output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "Thuật toán chạy quá lâu, đã dừng");
                }
            } catch (java.io.IOException | InterruptedException e) {
                process.destroyForcibly();
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi khi chạy thuật toán gợi ý");
            }
            // Chỉ giữ phần cuối log để trả về giao diện
            String tail = output.length() > 4000 ? output.substring(output.length() - 4000) : output;
            return new RebuildResult(process.exitValue(), tail.strip(), status());
        } finally {
            running.set(false);
        }
    }
}
