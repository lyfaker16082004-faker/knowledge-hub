# Tạo vector TF-IDF cho mọi tài liệu đã duyệt và ghi vào bảng document_vectors của MySQL.
# Spring Boot đọc bảng này để tính "Gợi ý cho bạn" (Java không tách từ tiếng Việt được nên phần NLP nằm ở đây).
#
# Chạy (đứng ở thư mục gốc project):
#   python ai/recommender/build_vectors.py            # tạo lại toàn bộ vector và ghi vào MySQL
#   python ai/recommender/build_vectors.py --dry-run  # chỉ tính và in thống kê, không ghi
#
# Khi nào chạy: sau khi admin duyệt / gỡ tài liệu, và mỗi đêm (Task Scheduler / cron).
# Mỗi lần chạy TẠO LẠI TOÀN BỘ: TF-IDF cần một từ điển chung, thêm lẻ từng tài liệu thì từ mới không được tính
# và trọng số IDF cũ dần sai. Vài nghìn tài liệu chỉ mất vài giây.
#
# Cách làm sạch, tách từ và tham số TF-IDF giống notebook 05, 06, 09, 10 của phần nghiên cứu recommender-lab
# (đã chọn ở notebook 12; lab để ngoài project).
# Chỉ đọc tài liệu, nhãn (không đọc thông tin người dùng). Mật khẩu DB đọc từ cấu hình backend (ai/db.py).

import argparse
import html
import json
import os
import re
import subprocess
import sys
import time
import unicodedata
from datetime import datetime, timezone

import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from underthesea import word_tokenize

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from db import _chay_sql, _mysql, doc_cau_hinh_db  # noqa: E402

MO_HINH = "tfidf"

# ------------------------------------------------------------------ làm sạch (notebook 05, 06)
THE_HTML = re.compile(r"<[^>]+>")
XUONG_DONG_HTML = re.compile(r"(?i)</p>|<br\s*/?>")
LINK = re.compile(r"https?://\S+|www\.\S+")
LINK_MARKDOWN = re.compile(r"\[([^\]]*)\]\([^)]*\)")
DONG_GHI_NGUON = re.compile(r"(?i)^\W*(nguồn|giấy phép|trang gốc|license|source)\s*\W*:")

# Kiểu dấu cũ -> mới ("hoá" -> "hóa"), chỉ khi vần đứng cuối âm tiết
DOI_DAU = {"oá": "óa", "oà": "òa", "oả": "ỏa", "oã": "õa", "oạ": "ọa",
           "oé": "óe", "oè": "òe", "oẻ": "ỏe", "oẽ": "õe", "oẹ": "ọe",
           "uý": "úy", "uỳ": "ùy", "uỷ": "ủy", "uỹ": "ũy", "uỵ": "ụy"}
MAU_DAU_CU = re.compile(r"(?<!q)(" + "|".join(DOI_DAU) +
                        r")(?![a-zàáảãạăắằẳẵặâấầẩẫậêếềểễệôốồổỗộơớờởỡợưứừửữựiíìỉĩịyýỳỷỹỵnmcpt])")


def thong_nhat_dau(s):
    return MAU_DAU_CU.sub(lambda m: DOI_DAU[m.group(1)], s)


def lam_sach(s):
    s = s or ""
    s = XUONG_DONG_HTML.sub("\n", s)
    s = THE_HTML.sub(" ", s)
    s = "\n".join(d for d in s.splitlines() if not DONG_GHI_NGUON.match(d.strip()))
    s = LINK_MARKDOWN.sub(r"\1", s)
    s = re.sub(r"\*\*|__", " ", s)
    s = re.sub(r"(?m)^\s*#+\s", " ", s)
    s = html.unescape(s)
    s = LINK.sub(" ", s)
    s = unicodedata.normalize("NFC", s)
    return re.sub(r"\s+", " ", s).strip()


def chuan_hoa_nhan(s):
    s = unicodedata.normalize("NFC", s or "").lower().strip()
    s = re.sub(r"\s+", " ", s.lstrip("#").replace("-", " ").replace("_", " ")).strip()
    return thong_nhat_dau(s)


# ------------------------------------------------------------------ văn bản cho TF-IDF (notebook 09)
TU_DUNG = set('''
và là của các những cho với trong được này có một để khi từ theo về như cũng đã đang sẽ
thì mà nên nếu vì do bởi tại trên dưới ra vào lên xuống rất nhiều ít hơn nhất mỗi mọi
không chưa đều chỉ còn lại nữa hay hoặc tuy nhưng vẫn cùng sau trước giữa ngoài qua
nó họ chúng_ta tôi bạn mình người cái việc điều kia đó đây ấy nào gì sao thế
bao_gồm được_gọi có_thể một_số các_loại ví_dụ là_một đây_là những_gì tài_liệu gồm
the a an of to in and or for on with by is are be as at from that this it its into
'''.split())
TOKEN = re.compile(r"\w+")
KY_HIEU = {"c++": " cplusplus ", "c#": " csharp ", ".net": " dotnet ", "f#": " fsharp "}


def token_tfidf(s):
    if not s:
        return []
    s = thong_nhat_dau(s.lower())
    for k, v in KY_HIEU.items():
        s = s.replace(k, v)
    tach = word_tokenize(s, format="text")
    return [t for t in TOKEN.findall(tach)
            if t not in TU_DUNG and len(t) > 1 and not t.replace("_", "").isdigit()]


def van_ban(tl):
    """Tiêu đề ×2 + nhãn ×2 (mỗi nhãn một từ ghép) + tóm tắt + mô tả."""
    tieu_de, tom_tat, mo_ta = lam_sach(tl["title"]), lam_sach(tl["summary"]), lam_sach(tl["description"])
    if tom_tat and tom_tat in mo_ta:          # tóm tắt chép lại trong mô tả -> bỏ phần lặp
        mo_ta = mo_ta.replace(tom_tat, " ")
    nhan = sorted({n for n in (chuan_hoa_nhan(t) for t in tl["tags"]) if len(n) > 1})
    nhan = [n.replace(" ", "_") for n in nhan]
    return " ".join(token_tfidf(tieu_de) * 2 + nhan * 2 + token_tfidf(tom_tat) + token_tfidf(mo_ta))


# ------------------------------------------------------------------ MySQL
# Phải khớp entity DocumentVector (backend) và docs/database/document-vectors.sql
TAO_BANG = """
CREATE TABLE IF NOT EXISTS document_vectors (
  document_id BIGINT NOT NULL PRIMARY KEY,
  model VARCHAR(20) NOT NULL,
  term_count INT NOT NULL,
  vector MEDIUMTEXT NOT NULL,
  built_at DATETIME(6) NOT NULL
)"""


def doc_tai_lieu(db):
    """Tài liệu đang hiện trên thư viện (đã duyệt, chủ đề đang bật) kèm nhãn."""
    cau = ("SELECT JSON_OBJECT('id', d.id, 'title', d.title, 'summary', d.summary, 'description', d.description, "
           "'tags', (SELECT JSON_ARRAYAGG(t.name) FROM document_tags dt JOIN tags t ON t.id = dt.tag_id "
           "         WHERE dt.document_id = d.id)) "
           "FROM documents d JOIN categories c ON c.id = d.category_id AND c.active = 1 "
           "WHERE d.status = 'PUBLISHED' ORDER BY d.id")
    ds = [json.loads(d) for d in _chay_sql(cau, db)]
    for tl in ds:
        tl["tags"] = tl["tags"] or []
    return ds


def ghi_vector(db, dong, luc):
    """Xóa vector cũ và ghi vector mới trong một transaction: web luôn đọc được bộ cũ hoặc bộ mới, không lẫn."""
    sql = ["SET NAMES utf8mb4;", TAO_BANG + ";", "START TRANSACTION;", "DELETE FROM document_vectors;"]
    for i in range(0, len(dong), 200):
        gia_tri = ",\n".join(f"({d},'{MO_HINH}',{n},'{v}','{luc}')" for d, n, v in dong[i:i + 200])
        sql.append(f"INSERT INTO document_vectors (document_id, model, term_count, vector, built_at) VALUES\n{gia_tri};")
    sql.append("COMMIT;")
    lenh = [_mysql(), "--default-character-set=utf8mb4", "-h", db["host"], "-P", db["port"], "-u", db["user"],
            db["database"]]
    kq = subprocess.run(lenh, input="\n".join(sql).encode("utf-8"), capture_output=True,
                        env=dict(os.environ, MYSQL_PWD=db["password"]))
    if kq.returncode != 0:
        raise SystemExit("Ghi MySQL lỗi: " + kq.stderr.decode("utf-8", "replace").strip())


def main():
    ap = argparse.ArgumentParser(description="Tạo vector TF-IDF cho tài liệu và ghi vào MySQL")
    ap.add_argument("--dry-run", action="store_true", help="chỉ tính, không ghi vào MySQL")
    args = ap.parse_args()

    bat_dau = time.perf_counter()
    db = doc_cau_hinh_db()
    ds = doc_tai_lieu(db)
    if not ds:
        raise SystemExit("Không có tài liệu đã duyệt nào, giữ nguyên vector cũ.")
    van_ban_tl = [van_ban(tl) for tl in ds]

    # Ít tài liệu quá thì min_df = 2 / max_df = 0,5 có thể loại hết từ -> nới ra
    it = len(ds) < 10
    vec = TfidfVectorizer(token_pattern=r"\S+", lowercase=False, ngram_range=(1, 2),
                          min_df=1 if it else 2, max_df=1.0 if it else 0.5, sublinear_tf=True)
    X = vec.fit_transform(van_ban_tl).tocsr()   # mỗi dòng đã chuẩn hóa độ dài = 1 (norm="l2")

    dong, rong = [], []
    for i, tl in enumerate(ds):
        hang = X.getrow(i)
        if hang.nnz == 0:
            rong.append(tl["id"])
            continue
        thu_tu = np.argsort(hang.indices)
        cap = " ".join(f"{c}:{w:.5f}" for c, w in zip(hang.indices[thu_tu], hang.data[thu_tu]))
        dong.append((int(tl["id"]), int(hang.nnz), cap))

    print(f"Tài liệu: {len(ds)} | có vector: {len(dong)} | rỗng (không ghi): {len(rong)} {rong[:10]}")
    print(f"Từ điển: {len(vec.vocabulary_)} từ | trung bình {X.nnz / max(len(dong), 1):.1f} từ / tài liệu")
    if args.dry_run:
        print("--dry-run: không ghi vào MySQL")
        return
    luc = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S.%f")
    ghi_vector(db, dong, luc)
    print(f"Đã ghi {len(dong)} vector vào document_vectors (built_at {luc} UTC) "
          f"trong {time.perf_counter() - bat_dau:.1f} giây")


if __name__ == "__main__":
    main()
