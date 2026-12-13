-- =====================================================================
-- Bảng document_vectors: vector TF-IDF của tài liệu cho mục "Gợi ý cho bạn"
--
-- Môi trường dev (ddl-auto=update): Hibernate tự tạo bảng, không cần chạy file này.
-- Production (ddl-auto=validate): chạy file này một lần trước khi khởi động backend bản mới.
--   mysql --default-character-set=utf8mb4 -u <user> -p knowledge_hub < docs/database/document-vectors.sql
--
-- Bảng do recommender-lab/src/build_vectors.py ghi lại toàn bộ mỗi lần chạy; backend chỉ đọc.
-- Phải khớp entity DocumentVector và câu CREATE TABLE trong build_vectors.py.
-- =====================================================================

CREATE TABLE IF NOT EXISTS document_vectors (
  document_id BIGINT NOT NULL PRIMARY KEY,
  model VARCHAR(20) NOT NULL,
  term_count INT NOT NULL,
  vector MEDIUMTEXT NOT NULL,
  built_at DATETIME(6) NOT NULL
);
