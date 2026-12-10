# AI Pipeline — Tóm tắt tài liệu bằng Claude

Pipeline Python chạy **độc lập**, chưa nối vào Knowledge Hub: không đụng backend, frontend hay MySQL.
Đầu vào là một thư mục file tài liệu, đầu ra là file JSON / Markdown.

```
thư mục tài liệu ─► extract.py (lấy văn bản) ─► summarize.py (Claude) ─► output/
```

| File | Việc làm |
|---|---|
| `extract.py` | Lấy văn bản từ PDF, DOCX, PPTX, PPT, MD, TXT, ZIP, RAR. Quá 400.000 ký tự thì cắt và ghi rõ là đã cắt |
| `summarize.py` | Gửi văn bản cho Claude, nhận JSON đúng schema: tóm tắt, ý chính, đối tượng, trình độ, từ khóa |
| `pipeline.py` | Chạy cả quy trình, lưu kết quả, bỏ qua tài liệu đã tóm tắt, in chi phí |

## Cài đặt (một lần)

```powershell
cd ai-pipeline
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

Lấy API key tại https://console.anthropic.com (mục API Keys), rồi đặt vào biến môi trường
của cửa sổ PowerShell đang dùng. **Không ghi key vào code hay đẩy lên GitHub.**

```powershell
$env:ANTHROPIC_API_KEY = "sk-ant-..."
```

## Chạy

```powershell
# 1. Thử bước trích văn bản + ước lượng chi phí (KHÔNG gọi API, không tốn tiền)
.\.venv\Scripts\python.exe pipeline.py ..\web-docs --dry-run

# 2. Tóm tắt thử 2 tài liệu
.\.venv\Scripts\python.exe pipeline.py ..\web-docs --limit 2

# 3. Tóm tắt tất cả (tài liệu đã có kết quả sẽ được bỏ qua)
.\.venv\Scripts\python.exe pipeline.py ..\web-docs

# Đổi model cho rẻ hơn
.\.venv\Scripts\python.exe pipeline.py ..\web-docs --model claude-haiku-5-5
```

`..\web-docs` là thư mục mà `scripts/import_web_documents.py` tải tài liệu về; có thể trỏ tới thư mục bất kỳ.

## Kết quả (`output/`)

- `text/<file>.txt`: văn bản đã trích, để kiểm tra bước 1
- `summaries/<file>.json`: tóm tắt từng tài liệu, kèm số token đã dùng
- `summaries.jsonl`: gộp tất cả, mỗi dòng một tài liệu (dễ nạp vào database sau này)
- `report.md`: bảng tổng hợp dễ đọc

Ví dụ một bản ghi:

```json
{
  "file": "MIT6_006S20_lec1.pdf",
  "loai_file": "PDF",
  "so_trang": 9,
  "da_cat_bot": false,
  "model": "claude-opus-5-5",
  "tom_tat": "...",
  "y_chinh": ["...", "..."],
  "doi_tuong_phu_hop": "...",
  "trinh_do": "INTERMEDIATE",
  "tu_khoa": ["thuật toán", "..."],
  "ngon_ngu_goc": "tiếng Anh"
}
```

## Chi phí

| Model | Giá (vào / ra, mỗi 1 triệu token) |
|---|---|
| `claude-opus-5-5` (mặc định) | $4 / $20 |
| `claude-sonnet-5-5` | $2 / $10 |
| `claude-haiku-5-5` | $0.10 / $0.50 |

Với 18 file mẫu, `--dry-run` ước lượng ~650.000 token đầu vào, khoảng **$3 với Opus 5.5**
(khoảng $0.07 với Haiku 5.5). Phần lớn đến từ 5 file rất dài bị cắt ở 100.000 token.
Muốn giảm thì hạ `MAX_CHARS` trong `extract.py`.

## Lưu ý thiết kế

- **Prompt injection:** nội dung tài liệu do người dùng tải lên, được bọc trong `<tai_lieu>` và
  system prompt dặn Claude bỏ qua mọi chỉ dẫn bên trong. Không cấp tool nào cho Claude.
- **Structured output:** Claude bắt buộc trả JSON đúng schema, rồi Pydantic kiểm tra lại.
- **Từ chối / lỗi:** bật fallback phía server (`fallbacks="default"`); nếu vẫn bị từ chối thì báo lỗi
  và bỏ qua tài liệu đó. SDK tự thử lại khi gặp lỗi 429 / 5xx.
- **Effort `low`:** tóm tắt không cần suy luận sâu nên chạy nhanh và rẻ hơn.

## Bước tiếp theo (khi muốn nối vào dự án)

1. Thêm cột `ai_summary`, `ai_key_points`, `ai_summary_status` vào bảng `documents`.
2. Viết script đọc `summaries.jsonl` và ghi vào MySQL theo tên file của tài liệu.
3. Hoặc chuyển logic sang backend Java (job `@Scheduled` chạy sau khi admin duyệt).
4. Khi có nhiều tài liệu: dùng Message Batches API để giảm 50% chi phí.
