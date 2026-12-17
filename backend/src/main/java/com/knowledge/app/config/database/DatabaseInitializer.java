package com.knowledge.app.config.database;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Chuẩn bị database sau khi Hibernate đã tạo / kiểm tra xong các bảng.
 *
 * 1. Tạo chỉ mục FULLTEXT cho tìm kiếm tài liệu (Hibernate không tự tạo được loại chỉ mục này).
 * 2. Nếu database còn trống thì thêm dữ liệu bắt buộc (vai trò, chủ đề "Khác", lựa chọn trường "Khác"),
 *    xem InitialData. Từ lần chạy thứ hai trở đi bước này tự bỏ qua, nên không bị nhân đôi dữ liệu.
 *
 * Order(1): chạy trước các ApplicationRunner khác (ví dụ tạo admin cần có sẵn vai trò ADMIN).
 */
@Component
@Order(1)
public class DatabaseInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseInitializer.class);

    private final JdbcTemplate jdbc;
    private final InitialData initialData;

    public DatabaseInitializer(JdbcTemplate jdbc, InitialData initialData) {
        this.jdbc = jdbc;
        this.initialData = initialData;
    }

    @Override
    public void run(ApplicationArguments args) {
        createFullTextIndex();
        if (initialData.addIfEmpty()) {
            log.info("Empty database: added roles, the Other category and the Other institution");
        }
    }

    /** Chỉ mục FULLTEXT trên tiêu đề / tóm tắt / mô tả tài liệu (dùng cho MATCH ... AGAINST). */
    private void createFullTextIndex() {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics"
                        + " WHERE table_schema = DATABASE() AND table_name = 'documents'"
                        + " AND index_name = 'ft_documents_content'",
                Integer.class);
        if (count != null && count > 0) {
            return; // đã có rồi
        }
        jdbc.execute("ALTER TABLE documents ADD FULLTEXT INDEX ft_documents_content(title, summary, description)");
        log.info("Created FULLTEXT index ft_documents_content on documents");
    }
}
