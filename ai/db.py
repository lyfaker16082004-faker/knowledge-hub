# Đọc cấu hình MySQL của backend (giống Spring: application-dev.properties, backend/config ghi đè)
# và chạy câu SQL bằng mysql client. Mật khẩu chỉ truyền qua biến môi trường MYSQL_PWD, không in ra.

import glob
import os
import re
import shutil
import subprocess
from pathlib import Path

THU_MUC_GOC = Path(__file__).resolve().parents[1]

FILE_CAU_HINH = [
    THU_MUC_GOC / "backend" / "src" / "main" / "resources" / "application-dev.properties",
    THU_MUC_GOC / "backend" / "config" / "application-dev.properties",   # ghi đè file trên, giống Spring
]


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
