"""Tạo log tải tài liệu MẪU để demo Collaborative Filtering (chỉ dùng cho môi trường dev).

Mỗi người dùng (không phải admin) được gán một "sở thích" (nhóm chủ đề). Họ tải phần lớn tài liệu
trong nhóm đó và thỉnh thoảng tải một tài liệu ngoài nhóm. Thời gian tải rải trong 5 tháng gần nhất.
Nhờ vậy thuật toán sẽ tìm được những người có hành vi giống nhau.

    python seed_demo_downloads.py          # xem trước, không ghi
    python seed_demo_downloads.py --yes    # ghi vào database (chỉ khi bảng document_downloads đang trống)
    python seed_demo_downloads.py --yes --force   # vẫn ghi thêm dù đã có log
"""
from __future__ import annotations

import argparse
import random
from datetime import datetime, timedelta

from db import connect

PERSONAS = {
    "backend": ["Lập trình Java", "Cơ sở dữ liệu", "Công nghệ phần mềm", "Cấu trúc dữ liệu & giải thuật"],
    "ai": ["Lập trình Python", "Trí tuệ nhân tạo", "Toán rời rạc", "Cấu trúc dữ liệu & giải thuật"],
    "system": ["Hệ điều hành", "Mạng máy tính", "An toàn thông tin", "Điện toán đám mây"],
    "web": ["Frontend", "Công nghệ phần mềm", "Lập trình Python"],
    "business": ["Thương mại điện tử", "Kỹ năng học tập", "Khác"],
}
# Người dùng -> sở thích (theo dữ liệu mẫu seed_demo_data.py). Người không có trong danh sách: chọn theo vòng.
ASSIGN = {
    "nguyenvanan": "backend", "hoangminhduc": "backend", "lyvanphong": "backend",
    "tranthibinh": "ai", "lequangcuong": "ai", "buithilan": "ai", "trinhthuytrang": "ai",
    "vuthiha": "system", "dangvanhung": "system", "doquangminh": "web",
    "phamthidung": "business", "ngothinga": "business",
}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--yes", action="store_true", help="ghi vào database")
    parser.add_argument("--force", action="store_true", help="ghi thêm dù bảng đã có dữ liệu")
    parser.add_argument("--seed", type=int, default=2026)
    args = parser.parse_args()
    rnd = random.Random(args.seed)

    conn = connect()
    with conn.cursor() as cur:
        cur.execute("SELECT COUNT(*) FROM document_downloads")
        existing = cur.fetchone()[0]
        cur.execute("""
            SELECT u.id, u.username FROM users u
            WHERE u.status = 'ACTIVE' AND u.id NOT IN (
                SELECT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE r.name = 'ADMIN')
            ORDER BY u.id""")
        users = cur.fetchall()
        cur.execute("""
            SELECT d.id, d.title, c.name, MIN(f.id), MIN(f.original_name)
            FROM documents d JOIN categories c ON c.id = d.category_id
            JOIN document_files f ON f.document_id = d.id AND f.active = 1
            WHERE d.status = 'PUBLISHED' AND d.access_type = 'FREE'
            GROUP BY d.id, d.title, c.name""")
        docs = cur.fetchall()

    by_cat: dict[str, list[tuple]] = {}
    for doc in docs:
        by_cat.setdefault(doc[2], []).append(doc)

    now = datetime.now()
    rows = []
    names = list(PERSONAS)
    for idx, (user_id, username) in enumerate(users):
        persona = ASSIGN.get(username, names[idx % len(names)])
        liked = [d for cat in PERSONAS[persona] for d in by_cat.get(cat, [])]
        others = [d for d in docs if d not in liked]
        picks = rnd.sample(liked, k=max(1, round(len(liked) * rnd.uniform(0.45, 0.75))))
        picks += rnd.sample(others, k=min(len(others), rnd.randint(1, 2)))
        for doc in picks:
            times = 1 + (rnd.random() < 0.2)  # thỉnh thoảng tải lại
            for _ in range(times):
                # nhiều lượt tải gần đây hơn (tháng này đông nhất)
                days_ago = min(150, int(rnd.expovariate(1 / 35)))
                at = now - timedelta(days=days_ago, minutes=rnd.randint(0, 1439))
                rows.append((doc[0], doc[3], user_id, doc[1], doc[4], at))
        print(f"{username:16} [{persona:8}] tải {len(picks)} tài liệu")

    print(f"\nTổng {len(rows)} lượt tải mẫu (bảng hiện có {existing} dòng)")
    if not args.yes:
        print("Chạy lại với --yes để ghi vào database.")
        return
    if existing and not args.force:
        raise SystemExit("Bảng document_downloads đã có dữ liệu. Thêm --force nếu vẫn muốn ghi thêm.")
    with conn.cursor() as cur:
        cur.executemany(
            "INSERT INTO document_downloads (document_id, file_id, user_id, document_title, file_name,"
            " created_at, updated_at, version) VALUES (%s, %s, %s, %s, %s, %s, %s, 0)",
            [(d, f, u, t, n, at, at) for d, f, u, t, n, at in rows],
        )
    conn.commit()
    conn.close()
    print("Đã ghi.")


if __name__ == "__main__":
    main()
