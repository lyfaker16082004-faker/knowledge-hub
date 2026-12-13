-- =====================================================================
-- Bảng user_interests: chủ đề người dùng chọn là "quan tâm" (không bắt buộc)
--
-- Dùng làm hồ sơ ban đầu cho mục "Gợi ý cho bạn" khi người dùng chưa xem / tải / lưu
-- tài liệu nào. API: GET / PUT /api/users/me/interests.
--
-- Môi trường dev (ddl-auto=update): Hibernate tự tạo bảng, không cần chạy file này.
-- Production (ddl-auto=validate): chạy file này một lần trước khi khởi động backend bản mới.
--   mysql --default-character-set=utf8mb4 -u <user> -p knowledge_hub < docs/database/user-interests.sql
--
-- Phải khớp entity UserInterest.
-- =====================================================================

CREATE TABLE IF NOT EXISTS user_interests (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  version BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  category_id BIGINT NOT NULL,
  CONSTRAINT uk_user_interests_0 UNIQUE (user_id, category_id),
  CONSTRAINT fk_user_interests_user FOREIGN KEY (user_id) REFERENCES users (id),
  CONSTRAINT fk_user_interests_category FOREIGN KEY (category_id) REFERENCES categories (id)
);
