# Thư viện tài liệu — Sprint 2

## User Story và giao diện

| Story | Chức năng | Màn hình |
|---|---|---|
| US2.1 | Upload PDF/PPT/PPTX/DOCX/MD/TXT/ZIP/RAR tối đa 20 MiB; chọn môn học thì chủ đề tự điền theo môn (không có môn thì chọn chủ đề), tối đa 5 tags; tự gắn trường/ngành từ hồ sơ | #upload |
| US2.2 | Danh sách tài liệu đã đăng, xem chi tiết, sửa metadata và xóa mềm của chính tác giả | #my-documents |
| US2.3 | Xem chi tiết, kiểm tra quyền FREE/PRO, tải file thật; mỗi lần backend cấp file thành công ghi một document_downloads | #document/{id}, #mine |
| US2.4 | Tìm theo từ khóa trên tiêu đề, nhãn và tóm tắt, lọc môn học, trường/ngành, chủ đề, tag và FREE/PRO; sắp xếp và phân trang | #documents |
| US2.5 | Lưu/bỏ lưu idempotent; danh sách Đọc sau riêng cho từng tài khoản | #document/{id}, tab Đã lưu tại #mine |
| US2.6 | Admin xem PENDING, xem trước PDF/văn bản và trích nội dung Slide/Word; duyệt hoặc từ chối kèm lý do | #admin/documents |
| US2.7 | Admin thêm giáo trình chuẩn, sửa metadata, xóa mềm, ẩn và công bố lại tài liệu | #admin/documents, #admin/documents/new |

Trang của tôi có liên kết Tài liệu đã đăng. Admin dùng Kho tài liệu trong sidebar quản trị riêng.

## Trạng thái và quyền truy cập

Tài liệu mới của USER bắt đầu ở PENDING. Tài liệu do ADMIN thêm được công bố trực tiếp. Admin duyệt PENDING → PUBLISHED hoặc từ chối PENDING → REJECTED (bắt buộc lý do). Tác giả chỉnh sửa tài liệu của mình sẽ gửi lại PENDING và xóa kết quả duyệt cũ. Chỉnh sửa của admin giữ nguyên trạng thái.

Admin ẩn PUBLISHED → ARCHIVED; công bố lại ARCHIVED → PUBLISHED. Xóa mềm chuyển sang DELETED và không cho xem/tải công khai nữa. Lịch sử tải, file và bản ghi liên quan được giữ lại để bảo toàn dữ liệu. Danh sách bookmark chỉ hiện tài liệu đang PUBLISHED. Lịch sử tải vẫn hiện tài liệu đã ngừng công bố, với available=false.

Chỉ PUBLISHED có danh mục active xuất hiện trong tìm kiếm và chi tiết công khai. Chủ sở hữu/admin được xem chi tiết chưa công bố và bản xem trước riêng tư. Người dùng thường không được sửa/xóa tài liệu của người khác; admin được quản lý mọi tài liệu. Mỗi lần cập nhật/xóa/duyệt gửi version hiện tại; yêu cầu với version cũ trả 409, tránh ghi đè thay đổi của người khác.

Trường/ngành lúc người dùng upload lấy từ profile phía backend, không chỉ điền sẵn ở frontend. Nếu client gửi lựa chọn khác profile, API từ chối. Admin có thể chọn tổ chức cho giáo trình chuẩn. Khi tác giả sửa metadata, tổ chức ban đầu được giữ nguyên; việc đổi profile không tự đổi nhãn tài liệu cũ.

## API

Các API ghi/quản lý dùng JWT Bearer. Response JSON bọc ApiResponse; file trả binary, không lộ storage_key.

| Method | Endpoint | Chức năng |
|---|---|---|
| GET | /api/subjects?q=&categoryId=&limit= | Tìm môn học (không dấu), lọc theo chủ đề; mỗi môn kèm categoryId/categoryName |
| GET | /api/documents | q, category, subjectId, tag, access, institutionId, majorId, global, sort, page, size≤30 |
| GET | /api/documents/categories | Chủ đề có tài liệu đã công bố và số lượng |
| GET | /api/documents/stats | Thống kê tài liệu đã công bố và lượt tải |
| POST | /api/documents | Multipart metadata JSON + file; trả DocumentSummary |
| GET | /api/documents/{id} | Chi tiết; owner/admin có thêm status, reviewNote, version, canManage/canPreview |
| POST | /api/documents/{id}/summary | "Tóm tắt ý chính": Pro hoặc admin (thường → 403); tài liệu đã công bố (admin: mọi trạng thái trừ đã xóa). Gửi file đang dùng sang server Python `ai/summarizer` (127.0.0.1:8090) và trả `{status: DONE\|SKIPPED, overview[3 câu], sections[{title, sentences}], reason, method, seconds}` (tài liệu ≥ 1.000 từ có thêm 4–8 phần). Không lưu database. Server chưa chạy → 503 |
| POST | /api/documents/{id}/files/{fileId}/download | Tải tài liệu đã công bố và ghi lịch sử |
| GET | /api/documents/{id}/files/{fileId}/preview | Owner/admin; file riêng tư phục vụ kiểm duyệt; không ghi lịch sử tải |
| GET | /api/documents/{id}/files/{fileId}/preview-text | Owner/admin; trích văn bản PPTX/DOCX, liệt kê tệp trong ZIP, không ghi lượt tải |
| GET | /api/users/me/documents | Danh sách tài liệu chính mình: q, status, page, size |
| PUT | /api/users/me/documents/{id} | JSON version, metadata; kiểm tra tác giả, gửi duyệt lại |
| PUT | /api/users/me/documents/{id}/access | JSON version, accessType (FREE/PRO); tác giả đổi Miễn phí ↔ Pro. Lên Pro: tài liệu về PENDING, admin duyệt lại (tránh bán nội dung kém chất lượng). Về Miễn phí: áp dụng ngay |
| DELETE | /api/users/me/documents/{id}?version=... | Tác giả xóa mềm |
| GET | /api/admin/documents | ADMIN; danh sách toàn kho với q/status/page/size |
| PUT | /api/admin/documents/{id} | ADMIN sửa metadata bất kỳ tài liệu |
| DELETE | /api/admin/documents/{id}?version=... | ADMIN xóa mềm |
| POST | /api/admin/documents/{id}/review | ADMIN; JSON version, action, note; action APPROVE/REJECT/HIDE/RESTORE |
| PUT | /api/admin/documents/{id}/flags | ADMIN; JSON version, accessType (FREE/PRO), featured — đổi nhanh trong danh sách, trường null giữ nguyên |
| GET | /api/admin/documents/top-downloads?days=7\|30\|0&limit=10 | ADMIN; tổng lượt tải trong kỳ và tài liệu tải nhiều nhất (0 = từ trước tới nay) |
| GET | /api/pro/plans | Công khai; bảng giá gói Pro (tháng 29.000đ, năm 290.000đ) |
| POST | /api/users/me/pro | Đăng nhập; JSON plan (MONTHLY/YEARLY); tạo đơn và trả link thanh toán VNPAY |
| GET | /api/users/me/pro/orders | Đăng nhập; lịch sử mua Pro |
| DELETE | /api/users/me/pro | Đăng nhập; tự hủy Pro ngay (không hoàn tiền), đơn còn hạn chuyển CANCELLED |
| GET | /api/admin/users?pro=true | ADMIN; chỉ liệt kê tài khoản Pro còn hạn; /api/admin/users/pro-count trả số lượng |
| DELETE | /api/admin/users/{id}/pro | ADMIN; hủy Pro của một tài khoản |
| POST | /api/admin/users/{id}/pro | ADMIN; JSON plan (MONTHLY/YEARLY); cấp/gia hạn Pro thủ công, lưu đơn GRANTED 0đ, nối tiếp hạn cũ nếu đang Pro |
| GET | /api/admin/pro/orders?status=&q=&userId=&page=&size= | ADMIN; mọi đơn Pro kèm người mua, mã GD VNPAY, ngân hàng; q tìm theo người mua/mã đơn/mã GD |
| GET | /api/admin/dashboard?days=30 | ADMIN; biểu đồ trang Tổng quan: thành viên/tài liệu/bài viết/lượt tải mới theo ngày (7–90 ngày), doanh thu Pro 6 tháng, tài liệu đã công bố theo chủ đề, top trường theo số thành viên |
| GET | /api/admin/pro/stats | ADMIN; số tài khoản Pro, doanh thu tháng này và tổng (đơn PAID + CANCELLED), số đơn theo trạng thái |
| GET, POST | /api/admin/catalog/categories | ADMIN; mọi chủ đề kèm số tài liệu/bài viết; thêm chủ đề (JSON name, description) |
| PUT | /api/admin/catalog/categories/{id} | ADMIN; JSON name, description, active (ẩn/hiện) |
| PUT | /api/admin/catalog/categories/order | ADMIN; JSON ids — thứ tự mới từ trên xuống, phải đủ mọi chủ đề |
| GET, POST, PUT, DELETE | /api/admin/catalog/subjects[/{id}] | ADMIN; môn học, JSON {name, categoryId}; đổi chủ đề của môn thì tài liệu của môn chuyển theo; chỉ xóa được khi chưa tài liệu nào dùng (409) |
| GET | /api/admin/catalog/tags?q=&unused=&page=&size= | ADMIN; thẻ dùng nhiều nhất trước; unused=true lọc thẻ không ai dùng |
| POST | /api/admin/catalog/tags | ADMIN; JSON name — thêm thẻ (bỏ # ở đầu, trùng tên thì 409) |
| POST | /api/admin/catalog/tags/{id}/merge | ADMIN; JSON targetId — chuyển bài viết/tài liệu sang thẻ đích rồi xóa thẻ nguồn |
| DELETE | /api/admin/catalog/tags/{id} | ADMIN; gỡ thẻ khỏi mọi bài viết/tài liệu rồi xóa |
| DELETE | /api/admin/community/posts/{id} | ADMIN; xóa hẳn bài vi phạm cùng bình luận, lượt thích, lượt xem, đánh dấu, thẻ |
| DELETE | /api/admin/community/comments/{id} | ADMIN; xóa hẳn bình luận và mọi phản hồi bên dưới, trả về số bình luận đã xóa |
| GET | /api/admin/community/posts?authorId=, /comments?authorId= | ADMIN; xem mọi bài viết / bình luận của một người |
| GET | /api/payments/vnpay/return, /ipn | VNPAY gọi về sau thanh toán; kiểm tra chữ ký rồi bật Pro |
| GET | /api/users/me/library/stats | Thống kê tải/lưu của chính mình |
| GET | /api/users/me/downloads | Lịch sử tải riêng theo user, phân trang |
| GET | /api/users/me/bookmarks | Tài liệu đã lưu còn công bố, phân trang |
| POST | /api/users/me/bookmarks/{id} | JSON saved=true/false; idempotent |

Metadata upload/sửa:

```json
{
  "title": "Đề ôn tập Java",
  "summary": "Tóm tắt nội dung",
  "description": "Nội dung chi tiết và nguồn tài liệu",
  "categoryId": 1,
  "subjectId": 1,
  "tags": ["Java", "Ôn tập"],
  "level": "BEGINNER",
  "accessType": "FREE"
}
```

ID chủ đề/môn học lấy từ API; không giả định ID mẫu luôn bằng 1. subjectId/tags có thể bỏ trống. accessType là FREE (ai đăng nhập cũng tải) hoặc PRO (chỉ tác giả và tài khoản Pro còn hạn mới tải). Tài khoản lên Pro bằng cách mua gói qua VNPAY ở trang #pro, xem docs/vnpay-huong-dan.docx.

## Tìm kiếm và lưu trữ

Từ khóa (TextUtils.wordsCondition): bỏ khoảng trắng thừa và dấu # đầu từ, không phân biệt hoa/thường và dấu (collation utf8mb4_unicode_ci), "đ" coi như "d". Tài liệu khớp khi **mọi từ** đều có mặt (không cần liền nhau) trong tiêu đề hoặc nhãn, hoặc khi tóm tắt chứa **nguyên cụm liền nhau**. Không tìm trong mô tả (dài, dễ ra kết quả lạc đề). Dấu phẩy/chấm phẩy tách các cụm thay thế nhau: "an ninh mạng, bảo mật" = cụm 1 HOẶC cụm 2.

Thứ tự kết quả: tiêu đề chứa nguyên cụm liền nhau > tiêu đề có đủ các từ > khớp nhãn > chỉ khớp tóm tắt; cùng mức thì theo cách sắp xếp đã chọn (mới nhất, phổ biến...). Không dùng MATCH AGAINST natural language nữa vì chế độ đó chỉ cần một từ khớp ("an", "tin") nên trả về cả tài liệu không liên quan. Chỉ mục FULLTEXT ft_documents_content vẫn được DatabaseInitializer tạo nhưng hiện không dùng để lọc.

File lưu ở backend/storage/documents (Git bỏ qua; đổi bằng APP_STORAGE_DIR), tên UUID và đường dẫn private. Kiểm tra đuôi + nội dung: PDF signature, PPT compound document bằng Apache POI, PPTX/DOCX cấu trúc ZIP và giới hạn giải nén, MD/TXT UTF-8. Không chấp nhận macro Office đã nhận diện; giới hạn upload 20 MiB và tổng giải nén 100 MiB. Rollback sẽ dọn file mới. API tải kiểm tra file thuộc đúng document, tài khoản và quyền truy cập trước khi cấp bytes.

ZIP/RAR không bao giờ được giải nén trên server. ZIP được kiểm tra chữ ký, đọc bảng mục lục (tối đa 10.000 mục) và bị từ chối nếu chứa tệp thực thi (exe, msi, dll, scr, com, pif, vbs, lnk, cpl); mã nguồn như .js, .sh, .cmd vẫn được phép. RAR chỉ kiểm tra chữ ký RAR4/RAR5 vì Java không có sẵn trình đọc RAR. Bản xem thử của ZIP là danh sách tệp bên trong; RAR chỉ có thông báo hướng dẫn tải về.

PDF xem trong iframe; TXT/MD hiển thị văn bản; PPTX/DOCX có bản trích văn bản để kiểm duyệt. Bản trích không tái hiện đầy đủ định dạng/hình ảnh, admin có thể tải bản gốc để xem bằng PowerPoint/Word hoặc phần mềm tương thích. PPT cũ dùng tải bản xem trước. Xem trước không được tính là lượt tải phục vụ AI. Bộ đọc XML tắt DTD/thực thể ngoài và giới hạn nội dung trích.

Mỗi lần backend đọc/cấp file download thành công mới ghi lịch sử, không khẳng định người dùng đã lưu xong vào ổ đĩa. Lỗi quyền truy cập, sai file hoặc file thiếu không tạo bản ghi.

Dữ liệu khởi đầu (class InitialData) chỉ gồm vai trò, chủ đề, môn học và lựa chọn "Khác" (trường, ngành nạp từ CSV); không có tài liệu mẫu. Mọi file tài liệu nằm trong backend/storage/documents. Không bổ sung lại reports, moderation_actions hay audit_logs; ghi chú duyệt nằm trực tiếp trên documents.
