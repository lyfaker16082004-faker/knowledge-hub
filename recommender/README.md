# Recommender – Gợi ý tài liệu bằng Collaborative Filtering (Sprint 5 · US5.1)

Script Python đọc **bảng log tải tài liệu** (`document_downloads`), tìm những người dùng có hành vi giống nhau
và ghi kết quả gợi ý chéo vào bảng `user_recommendations`. Backend chỉ đọc bảng này để hiển thị mục
**"Gợi ý dành riêng cho bạn"** trên trang chủ.

## Thuật toán
1. Ma trận người dùng × tài liệu (implicit feedback): `r(u,d) = 1 + ln(số lần tải)`.
2. **User-based CF**: độ tương đồng cosine giữa hai người, lấy K = 20 láng giềng gần nhất (sim ≥ 0.05).
   `score(u,d) = Σ sim(u,v) · r(v,d)` trên các láng giềng đã tải `d`.
3. **Item-based CF** bổ sung khi user-based chưa đủ 20 gợi ý (tài liệu hay được tải cùng nhau).
4. Bỏ tài liệu đã tải hoặc chưa công bố. Lưu top 20 cho mỗi người.

Người dùng mới (chưa có log) được backend bổ sung bằng tài liệu đang thịnh hành 30 ngày qua.
Mục **"Thịnh hành tại Khoa của bạn"** do backend tính trực tiếp bằng SQL: tài liệu được sinh viên cùng
`faculty_id` tải nhiều nhất trong 30 ngày.

## Cài đặt (Windows)
```powershell
cd recommender
python -m venv .venv
.venv\Scripts\python.exe -m pip install -r requirements.txt
```
Thông tin MySQL lấy từ `backend/config/application-dev.properties` (hoặc biến môi trường
`KH_DB_URL`, `KH_DB_USER`, `KH_DB_PASSWORD`).

## Chạy
```powershell
.venv\Scripts\python.exe seed_demo_downloads.py --yes   # (chỉ dev) tạo log tải mẫu khi bảng còn trống
.venv\Scripts\python.exe recommend.py --evaluate         # đánh giá HitRate@10 (leave-one-out)
.venv\Scripts\python.exe recommend.py                    # tính và ghi gợi ý
```
Admin cũng có thể bấm **"Tính lại gợi ý"** trên trang Tổng quan: backend chạy script này
(cấu hình `app.recommender.python` / `app.recommender.script` trong `application.properties`).
Nên đặt lịch chạy định kỳ (VD: mỗi đêm) bằng Task Scheduler / cron.
