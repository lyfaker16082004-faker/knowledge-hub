# ai – phần Python chạy cùng web

Chỉ chứa code web cần khi chạy. Phần nghiên cứu (notebook, dữ liệu thử, so sánh mô hình) để ngoài project,
ở `D:\code\knowledge-hub-research\` (`recommender-lab`, `summarizer-lab`).

```powershell
pip install -r ai/requirements.txt
```

| Thư mục | Việc | Chạy (đứng ở thư mục gốc project) |
|---|---|---|
| `recommender/` | Tạo vector TF-IDF cho tài liệu đã duyệt, ghi bảng `document_vectors` cho mục "Gợi ý cho bạn". Backend tự đọc lại sau ≤ 5 phút | `python ai/recommender/build_vectors.py` (thêm `--dry-run` để chỉ xem thống kê). Chạy tay sau khi duyệt / gỡ tài liệu |
| `summarizer/` | Server tóm tắt tài liệu cho nút "Tóm tắt ý chính" (Pro). Người dùng bấm nút thì backend mới gọi, chờ kết quả và trả về luôn, không lưu database | `python ai/summarizer/summarizer_service.py` – để chạy song song với backend |
| `db.py` | Đọc cấu hình MySQL của backend (`backend/config/application-dev.properties`), chạy SQL bằng mysql client. Không in mật khẩu | (dùng chung) |

## Server tóm tắt

| | |
|---|---|
| Địa chỉ | `http://127.0.0.1:8090`, chỉ máy chạy web gọi được (đổi cổng: biến `SUMMARIZER_PORT`) |
| Khóa bí mật | Header `X-Summarizer-Key`, đọc từ `backend/config/summarizer.key` (tự tạo lần chạy đầu, thư mục đã gitignore) hoặc biến `SUMMARIZER_KEY` |
| `GET /health` | `{"status": "UP", "method": "textrank-sections-v2"}` |
| `POST /summarize` | `{"documentId": 12, "storageKey": "2026/12/abc.pdf"}` → `{"status": "DONE", "overview": [3 câu], "sections": [{"title": "Lịch sử", "sentences": [...]}], "language": "vi", "contentHash": "...", "method": "textrank-sections-v2", ...}`, hoặc `"status": "SKIPPED"` + `reason` (file < 200 từ, không có chữ, loại không hỗ trợ) |
| Lỗi | 400 tham số sai / đường dẫn thoát khỏi kho file · 401 sai khóa · 404 không có file · 413 file > 25 MB · 500 lỗi đọc file |
| Cách tóm tắt | Đọc file (`extract_text.py`) → làm sạch, tách câu, ghi mục của từng câu (`clean_text.py`) → `tom_tat_theo_phan` (`summarize.py`): lọc câu rác (bản quyền, câu hỏi, câu hướng dẫn, dòng mục lục, danh sách dính liền) → **Tổng quan** 3 câu (TextRank ưu tiên đầu bài) → tài liệu ≥ 1.000 từ thêm **từng phần** (theo tiêu đề mục PDF / tiêu đề slide, Word chia đều): < 5.000 từ tối đa 4 phần, còn lại tối đa 8 phần, mỗi phần 1–2 câu. Không cần GPU, ~0,1–1,5 giây / tài liệu |
| Không đụng DB | Backend gửi `storageKey`, server đọc file trong `backend/storage/documents` (hoặc `APP_STORAGE_DIR`), trả kết quả; backend trả thẳng cho trình duyệt, không lưu (file bị sửa thì lần bấm sau theo file mới) |
| Backend gọi | `POST /api/documents/{id}/summary` (Pro / admin) → gọi server này. Cấu hình `app.summarizer.*` trong `backend/src/main/resources/application.properties`. Server chưa bật thì nút báo "Dịch vụ tóm tắt chưa chạy" |

### Vì sao TextRank mà không dùng ViT5

Đã thử ViT5 (`VietAI/vit5-base-vietnews-summarization`, mô hình tự viết câu mới) trong phần nghiên cứu `summarizer-lab` (bước 4):

- **Bịa nội dung ở 5/6 tài liệu** (vd "SQL có thể sẽ thay thế hệ thống Unix") – với tài liệu học tập, sai kiến thức là lỗi nặng nhất.
- Đúng ý chính chỉ 1,0/3, TextRank ưu tiên đầu bài 3,0/3. Học trên tin tức nên viết giọng báo.
- Chậm và nặng: ~7–15 giây / tài liệu, nạp mô hình ~14 giây, cần GPU, mô hình ~900 MB; chỉ hiểu tiếng Việt.

TextRank chỉ chọn lại câu có sẵn nên **không bịa**, chạy < 1,5 giây trên CPU, cùng file luôn ra cùng kết quả.
Chi tiết, bảng điểm và các mô hình khác chưa thử: README của `summarizer-lab`.
