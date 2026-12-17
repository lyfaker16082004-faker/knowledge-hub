# Architecture

Backend: Java 21+, Spring Boot 4, MySQL 8, Maven Wrapper. Controller -> service interface -> service implementation -> Spring Data JPA repository. DTO tách API khỏi entity. Hibernate tạo/cập nhật 24 bảng từ các class @Entity (dev: ddl-auto=update, prod: validate); DatabaseInitializer tạo chỉ mục FULLTEXT và gọi InitialData để thêm vai trò, chủ đề, môn học, lựa chọn "Khác" khi database trống; trường và ngành nạp từ CSV.

Authentication: JWT HS256 (24h) + Spring Security Nimbus JOSE, BCrypt và phân vai trò ADMIN/MODERATOR/USER. JwtAuthenticationFilter kiểm chữ ký/issuer/audience/expiry, account status/auth_version và roles hiện tại. Stateless Bearer; không dùng cookie xác thực. Xem accounts.md.

Frontend: React + TypeScript + Vite. features/auth, features/user và features/admin chứa API/types/components/pages. shared/api xử lý lỗi và JWT trong sessionStorage; shared/components/ui chứa các thành phần dùng chung. App quản lý phiên và điều hướng hash cho home, documents, document detail, about, mine, account, users, organizations, people và person/{id}. features/documents và features/about chứa các trang công khai; MyLibraryPage đọc lịch sử/bookmark từ API. Vite proxy /api tới localhost:8080.

Dev và prod đều dùng MySQL, chỉ khác file cấu hình (application-dev.properties / application-prod.properties). Dự án kiểm thử thủ công, không còn test tự động.

Unicode: Java String, UTF-8 source/JDBC và MySQL utf8mb4_unicode_ci. Không dùng @Nationalized/NVARCHAR vì MySQL NVARCHAR ngụ ý utf8mb3.

Thư viện và trang cá nhân có API thực: catalogue, protected download, bookmark và download history. File mẫu riêng tư nằm trong classpath:library; quyền tải tài liệu Pro (tài khoản Pro mua qua VNPAY sandbox) được kiểm tra ở backend. Upload PDF/PPT/PPTX/DOCX/MD/TXT có API riêng tư và form tự điền tổ chức. Có API/UI theo dõi, danh sách cộng đồng và đọc feed bài đã xuất bản. Tạo/sửa bài hỏi đáp, bình luận, thanh toán và mô hình AI chưa có luồng nghiệp vụ. Không dùng Redis (đã bỏ thư viện khỏi pom.xml); Docker chưa dùng.
Organizations: institutions và majors (ngành dùng chung), tham chiếu nullable trong users/documents. OrganizationService xác thực selection; ProfileService xử lý hồ sơ. Thư viện lọc tổ chức trước, sort=popular dùng lượt tải 7 ngày. PrivateDocumentStorage lưu UUID ngoài static, kiểm tra định dạng và dọn khi rollback. Xem organizations.md.

Sprint 2: DocumentSearch uses bound JDBC parameters: every keyword word must match the title or a tag, or the summary must contain the whole phrase (escaped LIKE, accent-insensitive, comma = alternative phrases); ranked exact title phrase > all words in title > tag > summary only. DocumentServiceImpl enforces owner/admin management, optimistic versions, review transitions and soft deletion. OfficeTextPreview extracts PPTX/DOCX text without external XML entities. subjects and document_tags extend the catalogue; admin document management stays inside the dedicated sidebar layout.
