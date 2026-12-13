package com.knowledge.app.config.database;

import org.hibernate.dialect.MySQLDialect;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;

/**
 * Dialect MySQL của Hibernate, chỉ thêm một điều: bảng nào Hibernate tạo ra cũng dùng
 * bảng mã utf8mb4 (lưu được đầy đủ tiếng Việt và emoji), không phụ thuộc cài đặt của máy MySQL.
 *
 * Được khai báo trong application.yml (spring.jpa.properties.hibernate.dialect).
 * Câu lệnh tạo bảng sẽ có dạng: create table ... engine=InnoDB default charset=utf8mb4 ...
 */
public class MySqlUnicodeDialect extends MySQLDialect {

    public MySqlUnicodeDialect(DialectResolutionInfo info) {
        super(info);
    }

    @Override
    public String getTableTypeString() {
        return super.getTableTypeString() + " default charset=utf8mb4 collate=utf8mb4_unicode_ci";
    }
}
