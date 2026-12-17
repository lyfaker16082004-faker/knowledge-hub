# Server tóm tắt cho nút "Tóm tắt ý chính" (Pro): backend Spring gọi khi người dùng bấm nút, không lưu kết quả.
# Chạy (đứng ở thư mục gốc project):   python ai/summarizer/summarizer_service.py
#
# - Chỉ nghe 127.0.0.1 (máy khác không gọi được), mặc định cổng 8090 (đổi bằng SUMMARIZER_PORT).
# - Mọi yêu cầu (trừ /health) phải có header X-Summarizer-Key = khóa trong backend/config/summarizer.key.
#   Lần chạy đầu nếu chưa có file khóa thì tự tạo (thư mục backend/config đã gitignore).
# - Chỉ dùng thư viện chuẩn + extract_text.py, clean_text.py, summarize.py cùng thư mục. Không cần GPU, không nạp mô hình:
#   phần nghiên cứu (summarizer-lab, bước 4) đã chọn TextRank ưu tiên đầu bài vì ViT5 bịa nội dung.
#   Bản v2: Tổng quan 3 câu + tài liệu >= 1.000 từ có thêm 1-2 câu cho mỗi phần lớn (tối đa 4 / 8 phần), lọc câu rác.
# - Không đụng database: backend gửi storage_key, server trả bản tóm tắt, backend trả thẳng cho trình duyệt.
#
# API
#   GET  /health                     -> {"status": "UP", "method": ..., "version": ...}
#   POST /summarize  {"documentId": 12, "storageKey": "2026/12/abc.pdf"}
#        -> {"status": "DONE" | "SKIPPED", "overview": [3 câu], "sections": [{"title": "Lịch sử" | null, "sentences": [...]}],
#            "summary": "...", "sentences": [= overview], "method": ...,
#            "language": "vi", "contentHash": "...", "wordsRaw": ..., "wordsClean": ..., "reason": ..., "seconds": ...}
#        lỗi: 400 (thiếu / sai tham số), 401 (sai khóa), 404 (không có file), 413 (file quá lớn), 500

import hmac
import json
import os
import secrets
import sys
import threading
import time
import traceback
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

THU_MUC_SRC = Path(__file__).resolve().parent
sys.path.insert(0, str(THU_MUC_SRC))

from clean_text import xu_ly                      # noqa: E402
from extract_text import sha1, trich_chu          # noqa: E402
from summarize import tom_tat_theo_phan           # noqa: E402

GOC = THU_MUC_SRC.parents[1]
KHO_FILE = Path(os.environ.get("APP_STORAGE_DIR") or GOC / "backend" / "storage") / "documents"
FILE_KHOA = GOC / "backend" / "config" / "summarizer.key"
CONG = int(os.environ.get("SUMMARIZER_PORT", "8090"))
FILE_TOI_DA = 25 * 1024 * 1024         # web cho tải lên tối đa 20 MB (spring.servlet.multipart.max-file-size)
PHIEN_BAN = "textrank-sections-v2"     # trả kèm kết quả; đổi khi đổi cách tóm tắt
DONG_THOI = threading.Semaphore(2)     # tối đa 2 file xử lý cùng lúc (đọc PDF tốn CPU)


def doc_khoa():
    khoa = os.environ.get("SUMMARIZER_KEY")
    if khoa:
        return khoa.strip()
    if not FILE_KHOA.exists():
        FILE_KHOA.parent.mkdir(parents=True, exist_ok=True)
        FILE_KHOA.write_text(secrets.token_urlsafe(32), encoding="utf-8")
        print(f"Đã tạo khóa mới: {FILE_KHOA}")
    return FILE_KHOA.read_text(encoding="utf-8").strip()


def tim_file(storage_key):
    """storage_key do backend gửi (vd 2026/12/abc.pdf). Chặn '..' / đường dẫn tuyệt đối thoát khỏi kho file."""
    if not isinstance(storage_key, str) or not storage_key.strip():
        raise ValueError("thiếu storageKey")
    duong_dan = (KHO_FILE / storage_key).resolve()
    if not duong_dan.is_relative_to(KHO_FILE.resolve()):
        raise ValueError("storageKey không hợp lệ")
    return duong_dan


def tom_tat_file(duong_dan):
    t0 = time.time()
    tep = {**trich_chu(duong_dan), "content_hash": sha1(duong_dan), "extension": duong_dan.suffix.lower()}
    kq = {"contentHash": tep["content_hash"], "method": PHIEN_BAN}
    if tep["error"]:
        return {**kq, "status": "SKIPPED", "reason": tep["error"], "seconds": round(time.time() - t0, 2)}
    xl = xu_ly(tep)
    kq.update(language=xl["lang"], wordsRaw=xl["words_raw"], wordsClean=xl["words_clean"])
    if not xl["summarize"]:
        return {**kq, "status": "SKIPPED", "reason": xl["reason"], "seconds": round(time.time() - t0, 2)}
    kq_phan = tom_tat_theo_phan(xl["sentences"], xl["sentence_section"], xl["section_titles"], xl["words_clean"])
    cau = kq_phan["overview"]
    if not cau:
        return {**kq, "status": "SKIPPED", "reason": "không tách được câu", "seconds": round(time.time() - t0, 2)}
    return {**kq, "status": "DONE", "overview": cau, "sections": kq_phan["sections"], "summary": " ".join(cau),
            "sentences": cau, "reason": None, "seconds": round(time.time() - t0, 2)}


class XuLy(BaseHTTPRequestHandler):
    khoa = ""
    server_version = "KnowledgeHubSummarizer/1"

    def _tra(self, ma, du_lieu):
        body = json.dumps(du_lieu, ensure_ascii=False).encode("utf-8")
        self.send_response(ma)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path == "/health":
            return self._tra(200, {"status": "UP", "method": PHIEN_BAN})
        self._tra(404, {"error": "không có đường dẫn này"})

    def do_POST(self):
        if self.path != "/summarize":
            return self._tra(404, {"error": "không có đường dẫn này"})
        if not hmac.compare_digest(self.headers.get("X-Summarizer-Key", ""), self.khoa):
            return self._tra(401, {"error": "sai khóa"})
        try:
            do_dai = int(self.headers.get("Content-Length", "0"))
            if do_dai <= 0 or do_dai > 10_000:
                return self._tra(400, {"error": "thân yêu cầu không hợp lệ"})
            yeu_cau = json.loads(self.rfile.read(do_dai))
            duong_dan = tim_file(yeu_cau.get("storageKey"))
        except (ValueError, json.JSONDecodeError) as loi:
            return self._tra(400, {"error": str(loi)})
        if not duong_dan.is_file():
            return self._tra(404, {"error": "không tìm thấy file"})
        if duong_dan.stat().st_size > FILE_TOI_DA:
            return self._tra(413, {"error": "file quá lớn"})
        try:
            with DONG_THOI:
                kq = tom_tat_file(duong_dan)
        except Exception as loi:  # lỗi bất ngờ: trả 500, server vẫn chạy tiếp
            traceback.print_exc()
            return self._tra(500, {"error": f"{type(loi).__name__}: {loi}"[:300]})
        self._tra(200, {"documentId": yeu_cau.get("documentId"), **kq})

    def log_message(self, fmt, *args):   # log gọn, không in thân yêu cầu / khóa
        sys.stderr.write(f"[{self.log_date_time_string()}] {fmt % args}\n")


def main():
    XuLy.khoa = doc_khoa()
    from underthesea import sent_tokenize   # nạp trước để yêu cầu đầu tiên không chậm
    sent_tokenize("Khởi động.")
    server = ThreadingHTTPServer(("127.0.0.1", CONG), XuLy)
    print(f"Server tóm tắt chạy ở http://127.0.0.1:{CONG}  (kho file: {KHO_FILE}, cách: {PHIEN_BAN})")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
