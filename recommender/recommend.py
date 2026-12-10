"""Gợi ý tài liệu bằng Collaborative Filtering từ log tải tài liệu (Sprint 5 - US5.1).

Ý tưởng: "Những người tải tài liệu giống bạn cũng đã tải ... -> gợi ý cho bạn".

Các bước:
  1. Đọc bảng document_downloads -> ma trận người dùng x tài liệu (implicit feedback).
     Điểm r(u, d) = 1 + ln(số lần u tải d)   (tải lại nhiều lần thì quan tâm hơn, nhưng không tuyến tính).
  2. User-based CF: độ tương đồng cosine giữa 2 người dùng
         sim(u, v) = sum_d r(u,d) * r(v,d) / (||u|| * ||v||)
     Lấy K người giống nhất (láng giềng). Điểm gợi ý cho tài liệu d mà u chưa tải:
         score(u, d) = sum_{v in N(u), v đã tải d} sim(u, v) * r(v, d)
  3. Item-based CF (bổ sung khi user-based chưa đủ): tài liệu hay được tải cùng nhau.
         sim(i, j) = cosine trên vector người tải;  score(u, d) = sum_{i u đã tải} sim(i, d) * r(u, i)
  4. Bỏ tài liệu người dùng đã tải hoặc chưa công bố, lấy TOP_N, ghi vào bảng user_recommendations
     (xoá kết quả cũ, ghi lại toàn bộ trong 1 transaction).

Chạy:
    python recommend.py              # tính và ghi vào database
    python recommend.py --dry-run    # chỉ in kết quả, không ghi
    python recommend.py --evaluate   # đánh giá leave-one-out (HitRate@10) rồi thoát

Chỉ dùng thư viện chuẩn + PyMySQL (dữ liệu nhỏ, không cần numpy).
"""
from __future__ import annotations

import argparse
import math
import sys
import time
from collections import defaultdict
from datetime import datetime

from db import connect

K_NEIGHBORS = 20  # Số người "giống bạn" dùng để gợi ý
MIN_SIMILARITY = 0.05  # Bỏ qua người quá ít điểm chung
TOP_N = 20  # Số gợi ý lưu cho mỗi người
ITEM_CF_WEIGHT = 0.5  # Gợi ý item-based xếp sau user-based

Ratings = dict[int, dict[int, float]]  # user_id -> {document_id: rating}


# ---------------------------------------------------------------- đọc dữ liệu

def load(conn) -> tuple[Ratings, set[int]]:
    with conn.cursor() as cur:
        cur.execute(
            """
            SELECT dd.user_id, dd.document_id, COUNT(*)
            FROM document_downloads dd
            JOIN users u ON u.id = dd.user_id
            WHERE u.status = 'ACTIVE'
            GROUP BY dd.user_id, dd.document_id
            """
        )
        ratings: Ratings = defaultdict(dict)
        for user_id, doc_id, n in cur.fetchall():
            ratings[user_id][doc_id] = 1.0 + math.log(n)
        cur.execute("SELECT id FROM documents WHERE status = 'PUBLISHED'")
        published = {row[0] for row in cur.fetchall()}
    return dict(ratings), published


# ---------------------------------------------------------------- thuật toán

def _norms(vectors: dict[int, dict[int, float]]) -> dict[int, float]:
    return {k: math.sqrt(sum(x * x for x in v.values())) for k, v in vectors.items()}


def user_neighbors(ratings: Ratings) -> dict[int, list[tuple[int, float]]]:
    """K láng giềng gần nhất (cosine) của mỗi người dùng."""
    by_doc: dict[int, list[int]] = defaultdict(list)  # chỉ mục ngược: tài liệu -> người tải
    for u, docs in ratings.items():
        for d in docs:
            by_doc[d].append(u)
    norms = _norms(ratings)
    result = {}
    for u, docs in ratings.items():
        dots: dict[int, float] = defaultdict(float)
        for d, r in docs.items():
            for v in by_doc[d]:
                if v != u:
                    dots[v] += r * ratings[v][d]
        sims = [(v, dot / (norms[u] * norms[v])) for v, dot in dots.items()]
        sims = [s for s in sims if s[1] >= MIN_SIMILARITY]
        sims.sort(key=lambda s: -s[1])
        result[u] = sims[:K_NEIGHBORS]
    return result


def item_similarity(ratings: Ratings) -> dict[int, dict[int, float]]:
    """Cosine giữa các tài liệu dựa trên tập người tải chung."""
    items: dict[int, dict[int, float]] = defaultdict(dict)
    for u, docs in ratings.items():
        for d, r in docs.items():
            items[d][u] = r
    norms = _norms(items)
    sims: dict[int, dict[int, float]] = defaultdict(dict)
    for u, docs in ratings.items():
        ds = list(docs)
        for i in range(len(ds)):
            for j in range(i + 1, len(ds)):
                a, b = ds[i], ds[j]
                sims[a][b] = sims[a].get(b, 0.0) + docs[a] * docs[b]
    for a in sims:
        for b in sims[a]:
            sims[a][b] /= norms[a] * norms[b]
    # đối xứng
    full: dict[int, dict[int, float]] = defaultdict(dict)
    for a in sims:
        for b, s in sims[a].items():
            full[a][b] = s
            full[b][a] = s
    return full


def recommend(ratings: Ratings, published: set[int], top_n: int = TOP_N):
    """Trả về {user_id: [(doc_id, score, neighbor_count, source), ...]}."""
    neighbors = user_neighbors(ratings)
    item_sims = item_similarity(ratings)
    result = {}
    for u, mine in ratings.items():
        scores: dict[int, float] = defaultdict(float)
        support: dict[int, int] = defaultdict(int)
        for v, sim in neighbors[u]:
            for d, r in ratings[v].items():
                if d not in mine and d in published:
                    scores[d] += sim * r
                    support[d] += 1
        picks = [(d, s, support[d], "USER_CF") for d, s in scores.items()]
        picks.sort(key=lambda p: (-p[1], -p[2], -p[0]))
        picks = picks[:top_n]

        if len(picks) < top_n:  # bổ sung bằng item-based
            taken = {p[0] for p in picks}
            item_scores: dict[int, float] = defaultdict(float)
            for i, r in mine.items():
                for d, s in item_sims.get(i, {}).items():
                    if d not in mine and d not in taken and d in published:
                        item_scores[d] += s * r * ITEM_CF_WEIGHT
            extra = sorted(item_scores.items(), key=lambda p: (-p[1], -p[0]))
            picks += [(d, s, 0, "ITEM_CF") for d, s in extra[: top_n - len(picks)]]
        result[u] = picks
    return result


# ---------------------------------------------------------------- đánh giá

def evaluate(ratings: Ratings, published: set[int], k: int = 10) -> None:
    """Leave-one-out: giấu 1 tài liệu của mỗi người, xem thuật toán có gợi ý lại nó trong top-k không."""
    hits = total = 0
    for u in list(ratings):
        if len(ratings[u]) < 3:
            continue
        hidden = max(ratings[u])  # giấu tài liệu có id lớn nhất (ổn định, lặp lại được)
        train = {x: dict(v) for x, v in ratings.items()}
        del train[u][hidden]
        recs = recommend(train, published, top_n=k)[u]
        total += 1
        hits += any(d == hidden for d, *_ in recs)
    if total:
        print(f"HitRate@{k} (leave-one-out) = {hits}/{total} = {hits / total:.1%}")
    else:
        print("Chưa đủ dữ liệu để đánh giá (cần người dùng tải >= 3 tài liệu)")


# ---------------------------------------------------------------- ghi kết quả

CREATE_TABLE = """
CREATE TABLE IF NOT EXISTS user_recommendations (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    score DOUBLE NOT NULL,
    neighbor_count INT NOT NULL,
    source VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    UNIQUE KEY uk_user_rec (user_id, document_id),
    KEY idx_user_rec_user (user_id, score)
) DEFAULT CHARSET = utf8mb4
"""


def save(conn, result) -> int:
    now = datetime.now()
    rows = [
        (u, d, round(score, 6), support, source, now)
        for u, picks in result.items()
        for d, score, support, source in picks
    ]
    with conn.cursor() as cur:
        cur.execute(CREATE_TABLE)
        cur.execute("DELETE FROM user_recommendations")
        if rows:
            cur.executemany(
                "INSERT INTO user_recommendations (user_id, document_id, score, neighbor_count, source, created_at)"
                " VALUES (%s, %s, %s, %s, %s, %s)",
                rows,
            )
    conn.commit()
    return len(rows)


def main() -> int:
    parser = argparse.ArgumentParser(description="Tính gợi ý tài liệu (Collaborative Filtering)")
    parser.add_argument("--dry-run", action="store_true", help="chỉ in kết quả, không ghi database")
    parser.add_argument("--evaluate", action="store_true", help="đánh giá HitRate@10 rồi thoát")
    args = parser.parse_args()

    started = time.perf_counter()
    conn = connect()
    try:
        ratings, published = load(conn)
        downloads = sum(len(v) for v in ratings.values())
        print(f"Đọc log: {len(ratings)} người dùng, {downloads} cặp (người, tài liệu), "
              f"{len(published)} tài liệu đã công bố")
        if args.evaluate:
            evaluate(ratings, published)
            return 0

        result = recommend(ratings, published)
        user_cf = sum(1 for picks in result.values() for p in picks if p[3] == "USER_CF")
        item_cf = sum(1 for picks in result.values() for p in picks if p[3] == "ITEM_CF")
        print(f"Gợi ý: {user_cf} từ người giống bạn (user-based), {item_cf} từ tài liệu liên quan (item-based)")

        if args.dry_run:
            for u, picks in list(result.items())[:5]:
                print(f"  user {u}: " + ", ".join(f"doc {d} ({s:.2f}, {src})" for d, s, _, src in picks[:5]))
            return 0
        saved = save(conn, result)
        print(f"Đã ghi {saved} dòng vào user_recommendations trong {time.perf_counter() - started:.2f}s")
        return 0
    finally:
        conn.close()


if __name__ == "__main__":
    sys.exit(main())
