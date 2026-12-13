-- =====================================================================
-- Dữ liệu mẫu cho bảng document_views (lượt xem trang chi tiết tài liệu)
--
-- Cách chạy (sau khi backend đã chạy một lần để Hibernate tạo bảng):
--   mysql --default-character-set=utf8mb4 -u <user> -p knowledge_hub < docs/database/seed-document-views.sql
--
-- - Chỉ thêm khi bảng còn trống, nên chạy lại nhiều lần không bị nhân đôi.
-- - Chỉ dùng tài liệu đã công bố và tài khoản đang hoạt động có sẵn trong database.
-- - Thời gian xem rải đều từ lúc công bố (tối đa 60 ngày trước) đến hiện tại (UTC), hơi dồn về gần đây.
-- - Tác giả không xem tài liệu của chính mình (giống quy tắc khi ghi lượt xem thật).
-- - Ngẫu nhiên có hạt giống (RAND(n)) nên mỗi lần chạy trên cùng dữ liệu cho kết quả gần giống nhau.
-- =====================================================================

SET @empty = (SELECT COUNT(*) = 0 FROM document_views);
SET @now = UTC_TIMESTAMP();
SET SESSION cte_max_recursion_depth = 5000;

-- Tài liệu đã công bố, xếp theo độ "nổi" (nổi bật, nhiều lượt tải/lưu) để lượt xem tập trung vào tài liệu hot
DROP TEMPORARY TABLE IF EXISTS seed_docs;
CREATE TEMPORARY TABLE seed_docs AS
SELECT d.id, d.author_id, d.major_id, d.published_at,
       ROW_NUMBER() OVER (ORDER BY d.featured DESC,
                                   (SELECT COUNT(*) FROM document_downloads x WHERE x.document_id = d.id)
                                 + (SELECT COUNT(*) FROM document_bookmarks b WHERE b.document_id = d.id) DESC,
                                   d.id) AS rk
FROM documents d
JOIN categories c ON c.id = d.category_id AND c.active = 1
WHERE d.status = 'PUBLISHED';

SET @ndocs = (SELECT COUNT(*) FROM seed_docs);

-- ---------------------------------------------------------------------
-- 1) Người đã đăng nhập xem tài liệu họ đã tải / đã lưu (1-3 lượt, trước lúc tải/lưu)
-- ---------------------------------------------------------------------
INSERT INTO document_views (document_id, viewer_id, visitor_hash, source, viewed_at, created_at, updated_at, version)
SELECT t.document_id, t.user_id, NULL,
       ELT(1 + FLOOR(RAND(11) * 4), 'library', 'search', 'related', 'home'),
       t.at, t.at, t.at, 0
FROM (
    SELECT a.document_id, a.user_id,
           GREATEST(COALESCE(sd.published_at, a.created_at),
                    a.created_at - INTERVAL FLOOR(5 + RAND(7) * 600) MINUTE - INTERVAL n.k DAY) AS at
    FROM (SELECT document_id, user_id, created_at FROM document_downloads
          UNION
          SELECT document_id, user_id, created_at FROM document_bookmarks) a
    JOIN seed_docs sd ON sd.id = a.document_id
    JOIN (SELECT 0 AS k UNION ALL SELECT 2 UNION ALL SELECT 6) n ON RAND(3) < 0.75 OR n.k = 0
    WHERE sd.author_id IS NULL OR sd.author_id <> a.user_id
) t
WHERE @empty;

-- ---------------------------------------------------------------------
-- 2) Người đã đăng nhập duyệt thư viện: mỗi cặp (người, tài liệu) có xác suất xem
--    cao hơn với tài liệu nổi và tài liệu cùng ngành với người dùng.
--    Số ngẫu nhiên được lưu vào bảng tạm trước để mỗi dòng chỉ bốc thăm một lần.
-- ---------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS seed_pairs;
CREATE TEMPORARY TABLE seed_pairs AS
SELECT sd.id AS doc_id, u.id AS user_id, sd.published_at,
       (0.10 + 0.35 * (1 - (sd.rk - 1) / GREATEST(@ndocs, 1))
             + IF(u.major_id IS NOT NULL AND u.major_id = sd.major_id, 0.30, 0)) / 2 AS chance,
       RAND(21) AS p, RAND(22) AS s, RAND(23) AS t
FROM seed_docs sd
JOIN users u ON u.status = 'ACTIVE' AND (sd.author_id IS NULL OR sd.author_id <> u.id)
JOIN (SELECT 1 AS rep UNION ALL SELECT 2) rep;

INSERT INTO document_views (document_id, viewer_id, visitor_hash, source, viewed_at, created_at, updated_at, version)
SELECT doc_id, user_id, NULL,
       CASE
           WHEN s < 0.30 THEN 'library'
           WHEN s < 0.50 THEN 'search'
           WHEN s < 0.65 THEN 'home'
           WHEN s < 0.80 THEN 'related'
           WHEN s < 0.92 THEN 'direct'
           WHEN s < 0.96 THEN 'bookmarks'
           ELSE 'history'
       END,
       at, at, at, 0
FROM (SELECT *, start_at + INTERVAL FLOOR(t * TIMESTAMPDIFF(MINUTE, start_at, @now)) MINUTE AS at
      FROM (SELECT *, GREATEST(COALESCE(published_at, @now - INTERVAL 60 DAY), @now - INTERVAL 60 DAY) AS start_at
            FROM seed_pairs) w) x
WHERE @empty AND p < chance;

DROP TEMPORARY TABLE IF EXISTS seed_pairs;

-- ---------------------------------------------------------------------
-- 3) Khách chưa đăng nhập: 250 trình duyệt giả, 1.200 lượt, dồn về tài liệu nổi
-- ---------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS seed_guests;
CREATE TEMPORARY TABLE seed_guests AS
WITH RECURSIVE seq (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM seq WHERE i < 1200)
SELECT i, RAND(31) AS d, RAND(32) AS v, RAND(33) AS s, RAND(34) AS t FROM seq;

INSERT INTO document_views (document_id, viewer_id, visitor_hash, source, viewed_at, created_at, updated_at, version)
SELECT doc_id, NULL, visitor, src, at, at, at, 0
FROM (
    SELECT sd.id AS doc_id,
           SHA2(CONCAT('seed-visitor-', FLOOR(g.v * 250)), 256) AS visitor,
           CASE
               WHEN g.s < 0.35 THEN 'search'
               WHEN g.s < 0.55 THEN 'direct'
               WHEN g.s < 0.75 THEN 'home'
               WHEN g.s < 0.90 THEN 'library'
               ELSE 'related'
           END AS src,
           GREATEST(COALESCE(sd.published_at, @now - INTERVAL 60 DAY), @now - INTERVAL 60 DAY)
               + INTERVAL FLOOR(POW(g.t, 0.8) * TIMESTAMPDIFF(MINUTE,
                     GREATEST(COALESCE(sd.published_at, @now - INTERVAL 60 DAY), @now - INTERVAL 60 DAY), @now)) MINUTE AS at
    FROM seed_guests g
    JOIN seed_docs sd ON sd.rk = 1 + FLOOR(POW(g.d, 1.8) * @ndocs)
) x
WHERE @empty;

DROP TEMPORARY TABLE IF EXISTS seed_guests;
DROP TEMPORARY TABLE IF EXISTS seed_docs;

SELECT COUNT(*) AS total_views,
       SUM(viewer_id IS NOT NULL) AS member_views,
       SUM(viewer_id IS NULL) AS guest_views,
       COUNT(DISTINCT document_id) AS documents_viewed,
       MIN(viewed_at) AS first_view, MAX(viewed_at) AS last_view
FROM document_views;
