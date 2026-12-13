# Bước 1 - Thu thập dữ liệu từ MySQL của web Knowledge Hub
# Chạy: python src/data_collection.py   (đứng ở thư mục recommender-lab)
#
# - Chỉ đọc (SELECT), không sửa gì trong database.
# - Mật khẩu DB đọc lúc chạy từ backend/config/application-dev.properties (đã gitignore),
#   chỉ truyền cho mysql qua biến môi trường MYSQL_PWD, không in ra, không ghi ra file.
# - Không xuất email, tên đăng nhập, mật khẩu: người dùng chỉ còn mã, ngành, trường.

import glob
import json
import os
import re
import shutil
import subprocess
from pathlib import Path

import pandas as pd

THU_MUC_LAB = Path(__file__).resolve().parents[1]
THU_MUC_GOC = THU_MUC_LAB.parent
DICH = THU_MUC_LAB / "dataset" / "raw"

FILE_CAU_HINH = [
    THU_MUC_GOC / "backend" / "src" / "main" / "resources" / "application-dev.properties",
    THU_MUC_GOC / "backend" / "config" / "application-dev.properties",   # ghi đè file trên, giống Spring
]

# Bảng cần lấy. Bảng chưa có (document_views sẽ thêm sau) thì bỏ qua.
BANG = [
    "documents", "categories", "subjects", "tags", "document_tags", "majors", "institutions",
    "users", "document_downloads", "document_bookmarks", "document_views",
]

# Cột không bao giờ xuất (thông tin cá nhân, bí mật, hoặc trùng với bảng documents)
COT_BO = {
    "password_hash", "email", "username", "display_name", "bio", "avatar_url", "auth_version",
    "email_verified", "last_login_at", "visitor_hash", "ip_address", "user_agent",
    "file_name", "document_title", "version",
}


def _giai_bien(gia_tri):
    """Giải dạng ${TEN_BIEN:mac_dinh} của Spring."""
    def thay(m):
        ten, _, mac_dinh = m.group(1).partition(":")
        return os.environ.get(ten, mac_dinh)
    return re.sub(r"\$\{([^}]*)\}", thay, gia_tri)


def doc_cau_hinh_db():
    cau_hinh = {}
    for file in FILE_CAU_HINH:
        if not file.exists():
            continue
        for dong in file.read_text(encoding="utf-8").splitlines():
            dong = dong.strip()
            if dong and not dong.startswith("#") and "=" in dong:
                khoa, gia_tri = dong.split("=", 1)
                cau_hinh[khoa.strip()] = _giai_bien(gia_tri.strip())
    url = cau_hinh.get("spring.datasource.url", "")
    m = re.match(r"jdbc:mysql://([^:/?]+)(?::(\d+))?/([^?]+)", url)
    if not m:
        raise SystemExit("Không đọc được spring.datasource.url trong cấu hình backend.")
    return {
        "host": m.group(1), "port": m.group(2) or "3306", "database": m.group(3),
        "user": cau_hinh.get("spring.datasource.username", "root"),
        "password": cau_hinh.get("spring.datasource.password", ""),
    }


def _mysql():
    duong_dan = shutil.which("mysql") or os.environ.get("MYSQL_EXE")
    if not duong_dan:
        ung_vien = sorted(glob.glob(r"C:\Program Files\MySQL\MySQL Server *\bin\mysql.exe"), reverse=True)
        duong_dan = ung_vien[0] if ung_vien else None
    if not duong_dan:
        raise SystemExit("Không tìm thấy mysql client. Đặt biến MYSQL_EXE trỏ tới mysql.exe.")
    return duong_dan


def _chay_sql(sql, db):
    lenh = [_mysql(), "--default-character-set=utf8mb4", "-h", db["host"], "-P", db["port"],
            "-u", db["user"], "-N", "-B", "--raw", db["database"], "-e", sql]
    kq = subprocess.run(lenh, capture_output=True, env=dict(os.environ, MYSQL_PWD=db["password"]))
    if kq.returncode != 0:
        raise RuntimeError(kq.stderr.decode("utf-8", errors="replace").strip())
    return [d for d in kq.stdout.decode("utf-8").splitlines() if d.strip()]


def xuat_bang(ten_bang, db):
    """Xuất 1 bảng ra dataset/raw/<bảng>.csv. Trả về DataFrame (rỗng nếu chưa có bảng)."""
    cot = _chay_sql("SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                    f"AND table_name = '{ten_bang}' ORDER BY ordinal_position", db)
    cot = [c for c in cot if c not in COT_BO]
    if not cot:
        return pd.DataFrame()
    cap = ", ".join(f"'{c}', `{c}`" for c in cot)
    sap_xep = "id" if "id" in cot else ", ".join(f"`{c}`" for c in cot[:2])
    # JSON_OBJECT giữ an toàn cho văn bản có xuống dòng, tab, tiếng Việt
    dong = _chay_sql(f"SELECT JSON_OBJECT({cap}) FROM `{ten_bang}` ORDER BY {sap_xep}", db)
    df = pd.DataFrame([json.loads(d) for d in dong], columns=cot)
    df.to_csv(DICH / f"{ten_bang}.csv", index=False, encoding="utf-8")
    return df


def thu_thap():
    DICH.mkdir(parents=True, exist_ok=True)
    db = doc_cau_hinh_db()
    ket_qua = []
    for ten in BANG:
        df = xuat_bang(ten, db)
        ket_qua.append({"bang": ten, "so_dong": len(df), "so_cot": df.shape[1],
                        "ghi_chu": "" if df.shape[1] else "chưa có bảng"})
        print(f"{ten:20s} -> {len(df)} dòng, {df.shape[1]} cột")
    return pd.DataFrame(ket_qua)


if __name__ == "__main__":
    thu_thap()
