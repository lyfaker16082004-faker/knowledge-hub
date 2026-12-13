# Recommender Lab – Gợi ý tài liệu theo nội dung cho Knowledge Hub

Thư mục **tách riêng khỏi ứng dụng**: thu thập dữ liệu, khám phá, tiền xử lý, rồi so sánh các cách gợi ý theo nội dung.
Chỉ khi chọn được cách tốt nhất mới đưa vào backend.

Dữ liệu lấy từ CSDL của web (MySQL), sau đó **thêm dữ liệu mẫu thẳng vào các file CSV** (cùng cột với CSDL) để đủ lớn.
Dữ liệu mẫu chỉ nằm trong lab, **không ghi vào CSDL**, không lấy từ Internet.

| File (`dataset/raw/`) | CSDL | + Mẫu | = Tổng |
|---|---|---|---|
| documents.csv | 53 | 411 | 464 |
| tags.csv | 140 | 291 | 431 |
| document_tags.csv | 134 | 1.241 | 1.375 |
| users.csv | 19 | 400 | 419 |
| document_views.csv | 1.530 | 5.073 | 6.603 |
| document_downloads.csv | 3 | 1.619 | 1.622 |
| document_bookmarks.csv | 4 | 598 | 602 |
| user_interests.csv | – | 400 | 400 (môn quan tâm của người dùng mẫu – đáp án khi đánh giá) |

Mã dữ liệu mẫu bắt đầu từ 100001 (tài liệu, nhãn), 900001 (người dùng), 1000001 (lượt xem / tải / lưu) để không trùng CSDL.
Một phần dữ liệu mẫu có để sẵn lỗi thường gặp (HTML, Markdown, dòng ghi nguồn, nhãn viết bẩn, đăng trùng…) để khám phá và xử lý.

> **Không chạy lại notebook 01** nếu muốn giữ dữ liệu mẫu: notebook này xuất lại bảng từ CSDL và ghi đè các file trên.

## Tiến độ

| Bước | Nội dung | Thư mục | Trạng thái |
|---|---|---|---|
| 1 | Thu thập dữ liệu từ MySQL (đã thêm dữ liệu mẫu vào file) | `notebooks/01_data_collection` | **xong** |
| 2 | EDA từng nhóm file | `notebooks/02_eda` | **xong** |
| 3 | Xử lý từng file (thiếu, ngoại lai, trùng, lỗi định dạng), rồi gộp thành `recommender_dataset.csv` | `notebooks/03_preprocessing` | **xong** |
| 4 | Chuẩn đầu vào, tạo vector TF-IDF và PhoBERT, đánh giá và chọn mô hình | `notebooks/04_modeling` (09–12) | **xong – chọn TF-IDF** |
| 5 | Bộ gợi ý “Gợi ý cho bạn” (theo người dùng), người mới / khách, chọn cấu hình xếp hạng | `notebooks/04_modeling/13_recommender.ipynb` | **xong** |
| 7 | Đưa cách tốt nhất vào backend | | chưa làm |

## Thư mục

```text
recommender-lab/
├── dataset/                                (gitignore – có mã người dùng)
│   ├── raw/                                # 11 bảng xuất từ MySQL + dữ liệu mẫu, user_interests.csv
│   ├── processed/
│   │   ├── documents_clean.csv             # 432 tài liệu đã làm sạch, đã xử lý thiếu và trùng
│   │   ├── duplicate_documents.csv         # 10 cặp (mã bị bỏ → mã giữ lại)
│   │   ├── document_tags_clean.csv         # 1.250 dòng (tài liệu, nhãn) đã chuẩn hóa
│   │   ├── interactions_clean.csv          # 7.617 lượt xem / tải / lưu của thành viên
│   │   └── recommender_dataset.csv         # FILE GỘP: 7.629 dòng × 13 cột đầu vào
│   ├── features/
│   │   ├── documents_model_input.csv       # text_tfidf, text_phobert cho 432 tài liệu
│   │   ├── tfidf_vectors.npz               # 432 × 2.978 (vector thưa)
│   │   └── phobert_vectors.npy             # 432 × 768
│   └── results/
│       ├── model_comparison.csv            # điểm 2 mô hình + mốc "Phổ biến"
│       ├── recommender_variants.csv        # điểm các cách xếp hạng
│       └── recommender_config.json         # cấu hình được chọn
├── notebooks/
│   ├── 01_data_collection/
│   │   └── 01_data_collection.ipynb        # xuất MySQL; bảng mô tả từng file lấy trường nào, để làm gì
│   ├── 02_eda/
│   │   ├── 02_eda_documents.ipynb
│   │   ├── 03_eda_tags.ipynb
│   │   └── 04_eda_interactions.ipynb       # users + xem + tải + lưu
│   ├── 03_preprocessing/
│   │   ├── 05_clean_documents.ipynb
│   │   ├── 06_clean_tags.ipynb
│   │   ├── 07_clean_interactions.ipynb
│   │   └── 08_merge_dataset.ipynb
│   └── 04_modeling/
│       ├── 09_prepare_model_inputs.ipynb   # tách từ tiếng Việt, đưa văn bản về dạng của từng mô hình
│       ├── 10_tfidf.ipynb
│       ├── 11_phobert.ipynb                # bkai-foundation-models/vietnamese-bi-encoder
│       ├── 12_evaluation.ipynb             # đánh giá gợi ý cho bạn: TF-IDF / PhoBERT / Phổ biến
│       ├── 13_recommender.ipynb            # bộ gợi ý hoàn chỉnh + chọn cấu hình
│       └── 14_try_recommender.ipynb        # nhập mã người dùng → ra danh sách gợi ý
├── src/
│   ├── data_collection.py                  # bản script của bước xuất MySQL
│   └── recommender.py                      # gợi ý cho bạn (bản script của notebook 13), chạy thử bằng dòng lệnh
└── requirements.txt
```

## Trường đầu vào (tên cột đúng như trong CSDL)

### Bộ tối thiểu – 7 bảng (bảng tải, lưu, xem có cùng nghĩa 3 cột)

| Bảng | Cột | Dùng để |
|---|---|---|
| `documents` | `id` | Khóa tài liệu |
| | `title` | Văn bản (trọng số ×2) |
| | `summary` | Văn bản |
| | `description` | Văn bản (bỏ HTML, Markdown, đoạn ghi nguồn) |
| | `subject_id` | Cùng môn → gần nhau; xếp đa dạng theo môn |
| | `category_id` | Cùng chủ đề → liên quan |
| | `major_id` | So khớp với ngành người dùng |
| `tags` | `name` | Tên nhãn (trọng số ×2) |
| `document_tags` | `document_id`, `tag_id` | Tài liệu nào có nhãn nào |
| `document_downloads`, `document_bookmarks` | `user_id`, `document_id`, `created_at` | Ai tải / lưu tài liệu nào, lúc nào |
| `document_views` | `viewer_id`, `document_id`, `viewed_at` | Ai xem tài liệu nào (cùng nghĩa 3 cột trên; khách: `viewer_id` trống) |
| `users` | `major_id` | Gợi ý theo ngành cho người mới chưa có lịch sử |

Điều kiện lọc (không phải đầu vào): `documents.status = 'PUBLISHED'`, `users.status = 'ACTIVE'`.

- “Tài liệu liên quan” (trang chi tiết) dùng câu SQL của web, không dùng mô hình.
- “Gợi ý cho bạn” cần thêm `document_downloads`, `document_bookmarks`, `document_views`, `users`.

### Có sẵn trong CSDL, chưa cần dùng

| Bảng.cột | Dùng khi nào |
|---|---|
| `documents.institution_id`, `users.institution_id` | Gợi ý tài liệu cùng trường |
| `documents.access_type`, `users.pro_until` | Khi có nhiều tài liệu Pro |
| `documents.published_at` | Khi tài liệu trải dài nhiều tháng (ưu tiên tài liệu mới) |
| `documents.author_id` | Coi tài liệu tự tải lên là một tín hiệu sở thích |
| `documents.level` | Gợi ý đúng trình độ |

### Đã thêm vào project: bảng `document_views`

| Bảng | Cột | Dùng để |
|---|---|---|
| `document_views` | `document_id`, `viewer_id`, `viewed_at` | Lượt xem tài liệu – tín hiệu hành vi nhiều nhất (khách: `viewer_id` trống, chỉ có `visitor_hash`) |
| | `source` | Biết người xem vào từ đâu (`related`, `search`, `library`…) để đo hiệu quả gợi ý |

Backend ghi một dòng mỗi lần mở trang chi tiết (cùng người xem lại trong 30 phút chỉ tính 1 lượt). Dữ liệu mẫu trong CSDL: `docs/database/seed-document-views.sql`. Lab lấy bảng này ở notebook 01, khám phá ở 04, gộp ở 07.

Trong lab, notebook 07 gộp lượt tải / lưu / xem thành một bảng với cột tự đặt `event` (loại tương tác: `view`, `download`, `bookmark`); notebook 08 gộp `tags.name` thành một cột `tags`. Đây là **cột tạo ra khi tiền xử lý**, không có trong CSDL.

## File gộp `recommender_dataset.csv`

Mỗi dòng là một tương tác kèm thông tin tài liệu; tài liệu chưa ai tương tác vẫn có 1 dòng (cột người dùng trống).

| Nhóm | Cột |
|---|---|
| Tương tác | `user_id`, `document_id`, `event`, `created_at`, `source`, `user_major_id` |
| Tài liệu | `title`, `summary`, `description`, `subject_id`, `category_id`, `major_id`, `tags` |

Văn bản đã sạch (không HTML, link, Markdown, dòng giấy phép, dấu cũ) nhưng **giữ nguyên chữ hoa, dấu câu, chưa tách từ** –
mỗi mô hình tiếng Việt cần dạng đầu vào khác nhau, sẽ chuẩn hóa sau khi chọn mô hình.

## Cách chạy

```powershell
cd D:\code\spring-boot-vscode\recommender-lab
python -m pip install -r requirements.txt
python -m jupyter notebook notebooks
```

Dữ liệu đã có sẵn trong `dataset/raw/` → chạy `02`–`04` (EDA), `05`–`08` (tiền xử lý), `09`–`12` (mô hình; `11` tải PhoBERT ≈ 540 MB ở lần đầu, nên có GPU). **Không chạy lại `01`** (sẽ ghi đè dữ liệu mẫu).
Mỗi notebook làm **mỗi ô một bước** và kết thúc bằng phần nhận xét.

## Tóm tắt EDA

| File | Phát hiện chính |
|---|---|
| documents.csv | 464 tài liệu, 72/72 môn; văn bản ngắn (trung vị 78 từ); thiếu ngành 31%; mô tả có HTML (67), Markdown (67), link (80), dòng ghi nguồn (47); 94 mô tả lặp tóm tắt; 12 nhóm đăng trùng; 22 chưa công bố |
| tags / document_tags | 431 nhãn nhưng gộp cách viết chỉ còn ~345 (`#Java`, `AGILE`, `bộ-nhớ-ảo`); 35% nhãn chỉ dùng cho 1 tài liệu; có `hoá`/`hóa`; **không được bỏ dấu** (`vi mô` ≠ `vĩ mô`) |
| users / xem / tải / lưu | 418 người hoạt động đều có lịch sử (4–23 tài liệu); ma trận thưa 2,9%; 18% lượt xem là của khách; 18% lượt xem đến từ “tài liệu liên quan”; đuôi dài (10% tài liệu chiếm 23% tương tác) |

## Phạm vi

Lab chỉ làm mục **“Gợi ý cho bạn”** (nhập người dùng → danh sách tài liệu). Mục *Tài liệu liên quan* ở trang chi tiết vẫn dùng câu SQL hiện có của web.

## Kết quả so sánh mô hình (nDCG@10, gợi ý cho bạn)

| Mô hình | Tất cả (417 người) | Người dùng thật (18) |
|---|---|---|
| **TF-IDF** | **0,236** | **0,095** |
| PhoBERT | 0,120 | 0,051 |
| Phổ biến (mốc) | 0,018 | 0,000 |

**Chọn TF-IDF**: gần gấp đôi PhoBERT, nhẹ (0,1 giây tạo vector, không cần GPU, vài ms / người).
PhoBERT hiểu nghĩa nhưng gom theo nghĩa rộng (*Java* ~ *Python*) và theo dạng tài liệu nên hay gợi ý lệch.

## Bộ gợi ý (notebook 13)

NLP (09–10) biến văn bản thành vector; **bộ gợi ý** dùng vector để ra quyết định:

| Trường hợp | Cách gợi ý |
|---|---|
| Có lịch sử | Hồ sơ sở thích = trung bình vector tài liệu đã xem / tải / lưu (tải, lưu ×3; giảm một nửa sau 30 ngày) → cosine với mọi tài liệu → bỏ tài liệu đã xem → top 10, kèm lý do “Vì bạn đã xem …” |
| Người mới đã chọn chủ đề quan tâm (chỉ có trên web) | Tài liệu phổ biến trong các chủ đề đã chọn, xen kẽ từng chủ đề, lý do “Vì bạn quan tâm: …” |
| Người mới có ngành | Tài liệu phổ biến cùng ngành |
| Chưa khai báo gì | Tài liệu phổ biến nhất, trải nhiều môn |

Thử các cách xếp hạng: chỉ **ưu tiên gần đây** giúp (người dùng thật 0,092 → 0,103); cộng độ phổ biến làm điểm giảm → không dùng.

## Chạy trên web (đã tích hợp)

| Phần | Việc |
|---|---|
| `src/build_vectors.py` (Python) | Đọc tài liệu đã duyệt từ MySQL → làm sạch, tách từ (giống notebook 05–09) → TF-IDF → ghi bảng `document_vectors`. Mỗi lần chạy tạo lại **toàn bộ** (vài giây) |
| Backend `RecommendationServiceImpl` | Giữ vector trong bộ nhớ, 5 phút kiểm tra bảng có bản mới thì nạp lại. Mỗi lần mở trang chủ: đọc lịch sử xem / tải / lưu **mới nhất** của người dùng → hồ sơ → cosine → top N kèm lý do |
| API | `GET /api/users/me/recommendations?size=5` (phải đăng nhập) |
| Chủ đề quan tâm | Bảng MySQL `user_interests` (chủ đề người dùng tự chọn; khác file `user_interests.csv` là đáp án đánh giá của lab), API `GET` / `PUT /api/users/me/interests`. Trang chủ mời người chưa có lịch sử chọn chủ đề (có nút Bỏ qua); đổi lại trong trang Cài đặt |
| Trang chủ | Mục “Gợi ý cho bạn”, bấm vào thẻ ghi lượt xem với `source = recommend` (admin dashboard đếm được) |

```powershell
python src/build_vectors.py            # chạy sau khi duyệt / gỡ tài liệu, và mỗi đêm
python src/build_vectors.py --dry-run  # chỉ xem thống kê
```

Khi nào cần chạy lại:

| Dữ liệu thay đổi | Cần chạy `build_vectors.py`? |
|---|---|
| Người dùng xem / tải / lưu thêm | **Không** – backend đọc lịch sử mới mỗi lần mở trang |
| Tài liệu bị gỡ / từ chối / xóa | **Không** – backend lọc theo trạng thái hiện tại |
| Tài liệu mới được duyệt, sửa tiêu đề / mô tả / nhãn | **Có** – chưa có vector thì chưa được gợi ý theo sở thích (vẫn có thể hiện ở phần phổ biến) |

## Thử gợi ý theo mã người dùng

Trong thư mục `recommender-lab` (sau khi đã chạy notebook 08–13):

```powershell
python src/recommender.py --user 129        # gợi ý cho người dùng 129
python src/recommender.py --guest           # khách chưa đăng nhập
python src/recommender.py --user 145 --k 5  # lấy 5 gợi ý
```

Hoặc mở `notebooks/04_modeling/14_try_recommender.ipynb`, sửa mã ở bước 3 hoặc dùng ô nhập ở bước 5.
Người dùng thật có mã 122, 129–145; người dùng mẫu từ 900001; mã không có lịch sử (VD 0) → gợi ý phổ biến.

## Bảo mật

- Mật khẩu DB đọc lúc chạy từ `backend/config/` (đã gitignore), chỉ truyền qua biến môi trường `MYSQL_PWD`, không in, không ghi ra file.
- Không xuất email, tên đăng nhập, mật khẩu; người dùng chỉ còn mã, trạng thái, ngành, trường.
- `dataset/` nằm trong `.gitignore`.
- Dữ liệu mẫu chỉ nằm trong `dataset/` của lab, không ghi vào CSDL.
