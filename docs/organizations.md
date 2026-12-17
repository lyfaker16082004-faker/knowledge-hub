# Trường / Tổ chức và Ngành học

## Dữ liệu
Hai bảng institutions và majors do Hibernate tạo từ entity Institution và Major.
- institutions: id, name (UNIQUE), type UNIVERSITY / COMPANY / OTHER, code (mã tuyển sinh, VD BKA, UNIQUE), short_name (tên viết tắt / tên gọi khác, cách nhau dấu phẩy), province.
- majors: id, code (mã ngành của Bộ GD&ĐT, VD 7480201, UNIQUE), name (UNIQUE), slug (tên không dấu để tìm), initials (chữ cái đầu để tìm viết tắt, VD "cntt"), field (lĩnh vực).
- Ngành **dùng chung cho mọi trường**, không thuộc trường nào. users và documents có institution_id và major_id, đều nullable và độc lập với nhau.
- Danh mục nạp từ CSV mỗi lần khởi động (bản ghi đã có thì bỏ qua, không ghi đè chỗ admin đã sửa):
  - backend/src/main/resources/data/institutions.csv (code;name;short_name;province) → InstitutionCatalogLoader (@Order(2)).
  - backend/src/main/resources/data/majors.csv (code;name;field) → MajorCatalogLoader (@Order(3)).
  - Mã trường và mã ngành cần đối chiếu danh mục chính thức của Bộ GD&ĐT.
- InitialData (database trống) chỉ thêm lựa chọn "Khác" (OTHER) cho người đi làm / tự do.

```mermaid
erDiagram
    institutions o|--o{ users : institution_id
    majors o|--o{ users : major_id
    institutions o|--o{ documents : institution_id
    majors o|--o{ documents : major_id
```

## API
| Method | Endpoint | Chức năng |
|---|---|---|
| GET | /api/institutions?q=&limit=20 | Tìm trường theo tên, tên viết tắt, mã, tỉnh (không phân biệt dấu, tối đa 50); không có q thì "Khác" lên đầu |
| GET | /api/institutions/{id} | Thông tin một trường (id, name, type, code, shortName, province) |
| GET | /api/majors?q=&limit=20 | Tìm ngành theo tên không dấu, viết tắt (cntt, qtkd) hoặc mã ngành (7480) |
| GET | /api/majors/{id} | Thông tin một ngành (id, code, name, field) |
| POST | /api/auth/register | Thêm institutionId, majorId tùy chọn |
| GET | /api/users/me | Có organization: institutionId/name/type, majorId/name |
| PUT | /api/users/me/profile | Cập nhật trường/ngành của chính mình; cần JWT Bearer |
| GET | /api/documents?institutionId=1&majorId=2 | Lọc theo trường và/hoặc ngành; hỗ trợ q, category, access, page, size |
| GET | /api/documents?global=true&majorId=2 | Toàn bộ thư viện, lọc theo ngành (global không kết hợp với institutionId) |
| GET | /api/documents?institutionId=1&sort=popular | Xếp theo lượt tải 7 ngày gần nhất, sau khi lọc |

Nếu không truyền institutionId và không bật global=true, backend lấy trường từ profile người đăng nhập. Profile chưa chọn trường hoặc có type OTHER sẽ xem toàn bộ.

Lọc tổ chức là công cụ khám phá, không phải rào cản truy cập riêng tư theo trường. Tài liệu đã công bố vẫn xem công khai; quyền tải phụ thuộc đăng nhập và loại tài liệu FREE/PRO (PRO cần tài khoản Pro).

## Giao diện
- Ô Trường và ô Ngành đều là ô tìm kiếm (SearchSelect): gõ không dấu, mũi tên + Enter để chọn, × để bỏ chọn. Hai ô độc lập.
- Đăng ký, Tài khoản của tôi: chọn trường và ngành.
- Thư viện: mặc định trường từ profile; lọc thêm theo ngành, môn học, nhãn, FREE/PRO.
- Đóng góp (#upload): trường/ngành lấy từ profile; ADMIN được chọn khi thêm giáo trình chuẩn.
- Quản trị → Trường / Ngành (#admin/organizations): cột trái quản lý trường, cột phải quản lý ngành.

## Upload và lưu trữ
Form hỗ trợ PDF, PPT/PPTX, DOCX, Markdown, TXT, ZIP, RAR tối đa 20 MB. File được lưu riêng tư tại backend/storage/documents, được Git bỏ qua; có thể cấu hình app.documents.storage-dir (biến môi trường APP_DOCUMENTS_STORAGE_DIR).

Backend xác thực metadata, trường/ngành, loại tải FREE/PRO và định dạng tệp; PDF kiểm tra signature, DOCX kiểm tra cấu trúc ZIP/Word cùng giới hạn giải nén, file văn bản cần UTF-8. Tên lưu vật lý dùng UUID, không dùng đường dẫn do client cung cấp. File được dọn nếu transaction thất bại. Download vẫn qua endpoint kiểm tra quyền, không có URL static trực tiếp.

Tài liệu của thành viên vào PENDING sau upload; ADMIN duyệt hoặc từ chối, tác giả chỉnh sửa sẽ gửi duyệt lại. ADMIN thêm giáo trình chuẩn được công bố trực tiếp. Xem library.md. Thanh toán trực tuyến chưa triển khai; tài liệu có phí cần access grant, còn tác giả có thể tải tài liệu của mình.

Ví dụ metadata cho multipart:
```json
{
  "title": "Đề ôn tập Java cuối kỳ",
  "summary": "Câu hỏi và bài tập ôn tập",
  "description": "Thông tin chi tiết",
  "categoryId": 1,
  "level": "BEGINNER",
  "accessType": "FREE",
  "institutionId": 1,
  "majorId": 1
}
```
Các ID là ví dụ; hãy dùng ID thực từ API danh mục.

## Ranking và AI
sort=popular đếm document_downloads.created_at trong 7 ngày UTC gần nhất, chỉ trên các tài liệu đã qua bộ lọc trường/ngành. Cách này là baseline dựa trên hành vi, chưa phải mô hình học máy. Profile và sự kiện tải là dữ liệu đầu vào có sẵn để tích hợp mô hình AI sau đó.

## Kiểm tra
Kiểm thử backend bao gồm đăng ký sai tổ hợp không tạo tài khoản, profile OTHER, mặc định trường/global/ngành, ranking không tính lượt tải cũ, upload/tải file thật và chặn sai định dạng. MySQL kiểm tra khóa ngoại kép trực tiếp trên user/document. Playwright chạy luồng đăng ký → upload tự điền → tải → lọc/ranking → đổi Khác → mobile.
## Đề xuất trường / ngành / môn học

Người dùng tìm không thấy trường, ngành (trang Cài đặt) hoặc môn học (trang đăng tài liệu) thì bấm **"+ Đề xuất thêm"** ngay trong ô tìm.
- Mục mới có `pending = 1` và `proposed_by` = id người đề xuất (cột chung của Institution, Major, Subject qua lớp cha ProposableEntity).
- Người đề xuất dùng được ngay; người khác chỉ thấy khi admin đã duyệt (các API tìm kiếm lọc `pending = 0 OR proposed_by = <người đang đăng nhập>`).
- Trùng tên với mục đã có (không phân biệt hoa thường, dấu, "đ" coi như "d") thì trả về mục đó, không tạo mới. Mỗi người tối đa 5 đề xuất chờ duyệt cho mỗi loại.
- Môn học đề xuất cần chọn chủ đề trước. Ngành đề xuất chưa có mã, admin bổ sung sau.
- Form đăng ký chưa đăng nhập nên chưa đề xuất được; người dùng đăng ký xong vào Cài đặt để đề xuất.

Admin xử lý ở Quản trị → Đề xuất (#admin/proposals): **Duyệt** (có thể sửa tên), **Gộp** vào mục đã có (hồ sơ, tài liệu đang dùng chuyển sang mục đó), **Từ chối** (xóa, ai đang chọn thì bỏ chọn).

| Method | Endpoint | Chức năng |
|---|---|---|
| POST | /api/proposals/institutions | Cần đăng nhập; {name, province?} |
| POST | /api/proposals/majors | Cần đăng nhập; {name} |
| POST | /api/proposals/subjects | Cần đăng nhập; {name, categoryId} |
| GET | /api/admin/proposals | ADMIN; mọi đề xuất chờ duyệt kèm người đề xuất, số thành viên/tài liệu đang dùng |
| POST | /api/admin/proposals/{institution\|major\|subject}/{id}/approve | ADMIN; {name?} sửa tên rồi duyệt |
| POST | /api/admin/proposals/{type}/{id}/merge | ADMIN; {targetId} gộp vào mục đã duyệt |
| DELETE | /api/admin/proposals/{type}/{id} | ADMIN; từ chối |

## Admin CRUD

Chọn Quản trị → Trường / Ngành (#admin/organizations).

API ADMIN: GET/POST /api/admin/institutions; PUT/DELETE /api/admin/institutions/{id}; GET/POST /api/admin/majors; PUT/DELETE /api/admin/majors/{id}.

Institution JSON: name, type (UNIVERSITY/COMPANY/OTHER), code, shortName, province. Major JSON: code, name, field. Tên và mã không được trùng; giữ ít nhất một OTHER; chặn xóa trường/ngành đang được hồ sơ hoặc tài liệu dùng. Trả 409 nếu xung đột; 403 nếu không ADMIN, 401 nếu thiếu JWT.
