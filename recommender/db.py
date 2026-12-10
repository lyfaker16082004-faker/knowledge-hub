"""Kết nối MySQL dùng chung cho các script gợi ý.

Thứ tự lấy thông tin kết nối:
  1. Biến môi trường KH_DB_URL / KH_DB_USER / KH_DB_PASSWORD (backend truyền vào khi admin bấm "Tính lại").
  2. File cấu hình local của backend: backend/config/application-dev.properties (không commit lên git).
"""
from __future__ import annotations

import os
import re
from pathlib import Path
from urllib.parse import urlparse

import pymysql

# Console Windows mặc định cp1252 -> in tiếng Việt bị lỗi
import sys

for _stream in (sys.stdout, sys.stderr):
    if hasattr(_stream, "reconfigure"):
        _stream.reconfigure(encoding="utf-8", errors="replace")

ROOT = Path(__file__).resolve().parent.parent
CONFIG_FILES = [
    ROOT / "backend" / "config" / "application-dev.properties",
    ROOT / "backend" / "src" / "main" / "resources" / "application-dev.properties",
]


def _read_properties() -> dict[str, str]:
    props: dict[str, str] = {}
    for path in CONFIG_FILES:
        if not path.is_file():
            continue
        for line in path.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            key, value = line.split("=", 1)
            props.setdefault(key.strip(), value.strip())
    return props


def _resolve(value: str) -> str:
    """Giải dạng ${ENV:mặc_định} của Spring."""
    m = re.fullmatch(r"\$\{([^:}]+)(?::(.*))?\}", value or "")
    if not m:
        return value
    return os.environ.get(m.group(1), m.group(2) or "")


def connect() -> pymysql.connections.Connection:
    props = _read_properties()
    url = os.environ.get("KH_DB_URL") or _resolve(props.get("spring.datasource.url", ""))
    user = os.environ.get("KH_DB_USER") or _resolve(props.get("spring.datasource.username", "root"))
    password = os.environ.get("KH_DB_PASSWORD")
    if password is None:
        password = _resolve(props.get("spring.datasource.password", ""))
    if not url.startswith("jdbc:mysql://"):
        raise SystemExit("Không tìm thấy cấu hình MySQL (KH_DB_URL hoặc backend/config/application-dev.properties)")
    parsed = urlparse(url[len("jdbc:"):])
    return pymysql.connect(
        host=parsed.hostname or "localhost",
        port=parsed.port or 3306,
        user=user,
        password=password,
        database=parsed.path.lstrip("/"),
        charset="utf8mb4",
        autocommit=False,
    )
