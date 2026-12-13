# Database Knowledge Hub

MySQL 8, **24 bảng**. Bảng **không** viết bằng tay bằng file SQL, mà do **Hibernate** tự tạo từ các class Java có `@Entity` trong
`backend/src/main/java/com/knowledge/app/model/entity/`.

## 1. Hibernate là gì, làm gì trong project này

Hibernate là thư viện **ORM** (Object–Relational Mapping): nối **class Java** với **bảng MySQL**.

| Bên Java | Bên MySQL |
|---|---|
| Một class có `@Entity` | Một bảng |
| Một thuộc tính (`private String title`) | Một cột |
| Một đối tượng (`new Document()`) | Một dòng |

Nhờ vậy ta chỉ cần viết class Java; Hibernate lo phần `CREATE TABLE`, `SELECT`, `INSERT`, `UPDATE`.

### Ví dụ: class `Document` → bảng `documents`

```java
@Entity                                  // class này là một bảng
@Table(name = "documents",               // tên bảng
       uniqueConstraints = @UniqueConstraint(name = "uk_documents_slug", columnNames = "slug")) // slug không được trùng
public class Document extends BaseEntity {   // kế thừa id, created_at, updated_at, version

    @Column(name = "title", nullable = false, length = 255)   // VARCHAR(255) NOT NULL
    private String title;

    @Column(name = "summary", nullable = false, columnDefinition = "TEXT")
    private String summary;

    @ManyToOne                                // nhiều tài liệu thuộc một chủ đề
    @JoinColumn(name = "category_id")         // -> cột khóa ngoại category_id
    private Category category;
}
```

Hibernate sinh ra câu lệnh tương đương:

```sql
create table documents (
    id bigint not null auto_increment,
    title varchar(255) not null,
    summary text not null,
    category_id bigint,
    ...
    primary key (id),
    constraint uk_documents_slug unique (slug),
    foreign key (category_id) references categories (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
```

### Các annotation hay gặp

| Annotation | Ý nghĩa |
|---|---|
| `@Entity` | Class này ứng với một bảng |
| `@Table(name = "...")` | Đặt tên bảng (và ràng buộc `unique`) |
| `@Id` + `@GeneratedValue(IDENTITY)` | Khóa chính, MySQL tự tăng |
| `@Column(nullable, length, columnDefinition)` | Cấu hình cột: bắt buộc hay không, độ dài, kiểu |
| `@ManyToOne` + `@JoinColumn` | Quan hệ nhiều – một, tạo cột khóa ngoại `xxx_id` |
| `@ManyToMany` + `@JoinTable` | Quan hệ nhiều – nhiều, Hibernate tạo thêm **bảng nối** (ví dụ `document_tags`) |
| `@Version` | Chống hai người sửa cùng lúc ghi đè lên nhau (optimistic lock) |
| `@MappedSuperclass` | Lớp cha chỉ để chia sẻ cột, không thành bảng riêng (`BaseEntity`) |

`BaseEntity` cho mọi bảng 4 cột chung: `id`, `created_at`, `updated_at`, `version`.
`created_at` / `updated_at` được điền tự động trong `@PrePersist` / `@PreUpdate`.

## 2. `ddl-auto`: Hibernate làm gì với bảng khi khởi động

| Giá trị | Hibernate làm gì | Dùng khi |
|---|---|---|
| `none` | Không đụng vào bảng | |
| `validate` | Chỉ **kiểm tra** bảng có khớp entity không; sai thì báo lỗi, không sửa | **prod** |
| `update` | Tạo bảng / thêm cột còn thiếu; **không xóa dữ liệu** | **dev** |
| `create` | Xóa hết bảng rồi tạo lại mỗi lần chạy → **mất dữ liệu** | thử nghiệm |
| `create-drop` | Như `create`, tắt app thì xóa luôn bảng | thử nghiệm |

Project chia 2 môi trường (profile):

| | dev (mặc định) | prod |
|---|---|---|
| File | `application-dev.properties` | `application-prod.properties` |
| `ddl-auto` | `update` | `validate` (đổi bằng biến `DDL_AUTO`) |
| Bật bằng | không cần làm gì | `SPRING_PROFILES_ACTIVE=prod` |

Lần đầu chạy prod trên database trống: chạy một lần với `DDL_AUTO=update` để tạo bảng, sau đó bỏ biến này.

## 3. Chuyện gì xảy ra khi backend khởi động

1. Hibernate đọc các class `@Entity` → tạo / cập nhật bảng (`update`).
2. `DatabaseInitializer` (`config/database/`) chạy tiếp:
   - Tạo chỉ mục **FULLTEXT** `ft_documents_content(title, summary, description)` cho ô tìm kiếm.
     Hibernate không tạo được loại chỉ mục này nên phải làm bằng SQL.
   - Nếu bảng `roles` còn trống (database mới) → class `InitialData` tự thêm vai trò, chủ đề, môn học, lựa chọn "Khác" (trường, ngành nạp từ CSV).
     Thêm bằng chính entity + repository (`roleRepository.save(role)`…), không cần file SQL.
     Không có tài liệu mẫu: dữ liệu để dùng thử lấy từ gói dữ liệu team (xem README).
     Từ lần chạy sau tự bỏ qua, không bị nhân đôi.
3. (Tùy chọn, chỉ ở dev) `AdminBootstrapConfig` tạo tài khoản admin đầu tiên khi bật `app.bootstrap.enabled=true`
   và đặt `APP_ADMIN_USERNAME`, `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD`.

## 4. Muốn thay đổi bảng thì làm sao

| Muốn | Làm |
|---|---|
| Thêm cột | Thêm thuộc tính + `@Column` vào entity, chạy lại backend → `update` tự thêm cột |
| Thêm bảng | Tạo class `@Entity` mới (+ repository), chạy lại → tự tạo bảng |
| Đổi tên / kiểu cột, xóa cột | `update` **không** làm. Tự chạy `ALTER TABLE ...` trong MySQL, hoặc xóa database dev để tạo lại |

Thêm cột `nullable = false` vào bảng đã có dữ liệu: các dòng cũ chưa có giá trị cho cột này,
MySQL sẽ tự điền giá trị rỗng (`''`, `0`…) hoặc báo lỗi tùy kiểu cột. Nên đặt giá trị mặc định rõ ràng,
ví dụ `columnDefinition = "varchar(20) not null default 'NEW'"`.

## 5. Danh sách 24 bảng

Mọi bảng đều có thêm `id`, `created_at`, `updated_at`, `version`.

**Tài khoản và phân quyền**

| Bảng | Entity | Ghi chú |
|---|---|---|
| users | User | Đăng nhập (email, username, mật khẩu BCrypt, trạng thái), hồ sơ (tên hiển thị, giới thiệu, ảnh, trường/ngành) **và** hạn Pro (`pro_until`) |
| pro_orders | ProOrder | Đơn mua gói Pro qua VNPAY: gói, số tiền, trạng thái PENDING/PAID/FAILED/CANCELLED/GRANTED (GRANTED = admin cấp thủ công, 0đ), mã giao dịch |
| roles | Role | ADMIN, MODERATOR, USER |
| user_roles | UserRole | User nào có vai trò nào |
| user_follows | UserFollow | Ai theo dõi ai |

**Tổ chức và phân loại**

| Bảng | Entity | Ghi chú |
|---|---|---|
| institutions | Institution | Trường / tổ chức |
| majors | Major | Ngành học dùng chung cho mọi trường (mã ngành của Bộ GD&ĐT) |
| categories | Category | Chủ đề (có thể có chủ đề cha) |
| subjects | Subject | Môn học (học phần cụ thể), mỗi môn thuộc một chủ đề qua `category_id` |
| tags | Tag | Thẻ, dùng chung cho bài viết và tài liệu |

**Thư viện tài liệu**

| Bảng | Entity | Ghi chú |
|---|---|---|
| documents | Document | Thông tin tài liệu, loại tải FREE/PRO, trạng thái duyệt |
| document_files | DocumentFile | File đính kèm (lưu ở `backend/storage`, bảng chỉ giữ đường dẫn) |
| document_tags | *(bảng nối của Document)* | Tài liệu – thẻ, do `@ManyToMany` tạo ra |
| document_downloads | DocumentDownload | Lịch sử tải |
| document_bookmarks | DocumentBookmark | Tài liệu đã lưu |
| document_views | DocumentView | Lượt xem trang chi tiết tài liệu: `viewer_id` (khách để trống, dùng `visitor_hash`), `source` (vào từ đâu), `viewed_at`. Dữ liệu mẫu: `docs/database/seed-document-views.sql` |
| document_vectors | DocumentVector | Vector TF-IDF của tài liệu cho mục “Gợi ý cho bạn”, do `recommender-lab/src/build_vectors.py` ghi lại toàn bộ (backend chỉ đọc). Production: `docs/database/document-vectors.sql` |
| user_interests | UserInterest | Chủ đề người dùng chọn là quan tâm (không bắt buộc), làm hồ sơ ban đầu cho “Gợi ý cho bạn” khi chưa có lịch sử. Production: `docs/database/user-interests.sql` |

**Cộng đồng hỏi đáp**

| Bảng | Entity | Ghi chú |
|---|---|---|
| posts | Post | Bài viết / câu hỏi, mỗi bài thuộc đúng một chủ đề (`category_id`) |
| post_tags | PostTag | Bài viết – thẻ |
| comments | Comment | Bình luận / câu trả lời (có `parent_id` để trả lời lồng) |
| post_likes | PostLike | Vote bài viết |
| comment_likes | CommentLike | Vote bình luận |
| bookmarks | Bookmark | Bài viết đã lưu |
| post_views | PostView | Lượt xem |
| notification_reads | NotificationRead | Đánh dấu đã đọc thông báo |

## 6. Quan hệ giữa các bảng

### Ba kiểu quan hệ

| Kiểu | Ý nghĩa | Làm trong database thế nào |
|---|---|---|
| **1 – N** (một – nhiều) | Một ngành có **nhiều** người dùng, mỗi người dùng chọn **một** ngành | Bảng "nhiều" giữ khóa ngoại: `users.major_id` |
| **N – N** (nhiều – nhiều) | Một bài viết có **nhiều** thẻ, một thẻ gắn vào **nhiều** bài viết | Cần **bảng nối** ở giữa: `post_tags(post_id, tag_id)` |
| **1 – 1** (một – một) | Mỗi người có đúng một hồ sơ | Gộp chung một bảng: hồ sơ nằm ngay trong `users` |

### Theo dõi: một bảng tự nối với chính nó

Một người **theo dõi được nhiều người**, và **được nhiều người theo dõi** → quan hệ **N – N giữa `users` với chính `users`**.
Bảng nối `user_follows` có 2 khóa ngoại cùng trỏ về `users`:

```text
user_follows
┌──────────────┬───────────────┐
│ follower_id  │ following_id  │      follower_id  = người bấm "Theo dõi"
├──────────────┼───────────────┤      following_id = người được theo dõi
│ An  (1)      │ Bình (2)      │  ->  An theo dõi Bình
│ An  (1)      │ Chi  (3)      │  ->  An theo dõi Chi      => An "đang theo dõi" 2 người
│ Chi (3)      │ Bình (2)      │  ->  Chi theo dõi Bình    => Bình "có 2 người theo dõi"
└──────────────┴───────────────┘
unique(follower_id, following_id): không theo dõi trùng 2 lần
```

- "An đang theo dõi ai?"  → `WHERE follower_id = 1`
- "Ai đang theo dõi Bình?" → `WHERE following_id = 2`

`comments` cũng tự nối với chính nó qua `parent_id` (câu trả lời cho một bình luận khác), và `categories` qua `parent_id` (chủ đề con).

### Toàn bộ quan hệ

**Người dùng**

| Quan hệ | Kiểu | Đọc là | Qua cột / bảng |
|---|---|---|---|
| users – roles | N – N | Một người có nhiều vai trò (USER + ADMIN); một vai trò có nhiều người | `user_roles` |
| users – users (theo dõi) | N – N | Theo dõi nhiều người, được nhiều người theo dõi | `user_follows` |
| institutions – users | 1 – N | Một trường có nhiều người dùng | `users.institution_id` |
| majors – users | 1 – N | Một ngành có nhiều người dùng | `users.major_id` |

**Tài liệu**

| Quan hệ | Kiểu | Đọc là | Qua cột / bảng |
|---|---|---|---|
| users – documents | 1 – N | Một người đăng nhiều tài liệu | `documents.author_id` |
| users – documents (duyệt) | 1 – N | Một admin duyệt nhiều tài liệu | `documents.reviewed_by_id` |
| categories – documents | 1 – N | Một chủ đề có nhiều tài liệu | `documents.category_id` |
| subjects – documents | 1 – N | Một môn học có nhiều tài liệu | `documents.subject_id` |
| institutions / majors – documents | 1 – N | Tài liệu thuộc trường / ngành nào | `documents.institution_id`, `major_id` |
| documents – document_files | 1 – N | Một tài liệu có thể có nhiều file | `document_files.document_id` |
| documents – tags | N – N | Tài liệu nhiều thẻ, thẻ nhiều tài liệu | `document_tags` |
| users – documents (lưu) | N – N | Một người lưu nhiều tài liệu, một tài liệu được nhiều người lưu | `document_bookmarks` |
| users – documents (tải) | N – N | Một người tải nhiều tài liệu, mỗi lần tải là một dòng | `document_downloads` (kèm `file_id`) |
| users – documents (xem) | N – N | Mỗi lượt mở trang chi tiết là một dòng; cùng người xem lại trong 30 phút chỉ tính 1 lượt; khách thì `viewer_id` để trống | `document_views` |
| users – pro_orders | 1 – N | Một người mua Pro nhiều lần | `pro_orders.user_id` |

**Cộng đồng**

| Quan hệ | Kiểu | Đọc là | Qua cột / bảng |
|---|---|---|---|
| users – posts | 1 – N | Một người viết nhiều bài | `posts.author_id` |
| categories – posts | 1 – N | Một chủ đề có nhiều bài viết, mỗi bài một chủ đề | `posts.category_id` |
| posts – tags | N – N | Bài viết nhiều thẻ | `post_tags` |
| posts – comments | 1 – N | Một bài có nhiều bình luận | `comments.post_id` |
| users – comments | 1 – N | Một người viết nhiều bình luận | `comments.author_id` |
| comments – comments | 1 – N | Một bình luận có nhiều câu trả lời | `comments.parent_id` |
| users – posts (vote) | N – N | Một người vote nhiều bài, một bài nhiều người vote | `post_likes` |
| users – comments (vote) | N – N | Như trên, cho bình luận | `comment_likes` |
| users – posts (lưu) | N – N | Lưu bài viết | `bookmarks` |
| users – posts (xem) | N – N | Lượt xem (người chưa đăng nhập thì `viewer_id` để trống) | `post_views` |
| users – notification_reads | 1 – N | Thông báo nào người dùng đã đọc | `notification_reads.user_id` |

Mẹo nhớ: bảng có **2 khóa ngoại** và tên ghép như `post_tags`, `user_follows`, `document_bookmarks`
gần như luôn là **bảng nối của quan hệ N – N**.

### Sơ đồ (ERD)

```mermaid
erDiagram
    users ||--o{ user_roles : ""
    roles ||--o{ user_roles : ""
    users ||--o{ user_follows : "follower_id"
    users ||--o{ user_follows : "following_id"
    institutions o|--o{ users : ""
    majors o|--o{ users : ""

    categories ||--o{ documents : ""
    subjects o|--o{ documents : ""
    users o|--o{ documents : "author / reviewed_by"
    documents ||--o{ document_files : ""
    documents ||--o{ document_tags : ""
    tags ||--o{ document_tags : ""
    users ||--o{ pro_orders : ""
    documents ||--o{ document_downloads : ""
    users ||--o{ document_downloads : ""
    documents ||--o{ document_bookmarks : ""
    users ||--o{ document_bookmarks : ""
    documents ||--o{ document_views : ""
    users o|--o{ document_views : ""

    users ||--o{ posts : "author"
    categories ||--o{ posts : ""
    posts ||--o{ post_tags : ""
    tags ||--o{ post_tags : ""
    posts ||--o{ comments : ""
    users ||--o{ comments : "author"
    comments o|--o{ comments : "parent"
    posts ||--o{ post_likes : ""
    users ||--o{ post_likes : ""
    comments ||--o{ comment_likes : ""
    users ||--o{ comment_likes : ""
    posts ||--o{ bookmarks : ""
    users ||--o{ bookmarks : ""
    posts ||--o{ post_views : ""
    users o|--o{ post_views : ""
    users ||--o{ notification_reads : ""
```

## 7. Quy tắc dữ liệu

- **Xóa mềm**: tài khoản, tài liệu, bài viết không bị `DELETE` khỏi bảng mà chuyển `status = DELETED`, để giữ lịch sử.
- **Không trùng lặp**: ràng buộc `unique` chặn like 2 lần, follow 2 lần, lưu 2 lần…
  Mỗi ràng buộc đều có tên (`uk_...`) để `update` không tạo lặp lại mỗi lần khởi động.
- **Mật khẩu** lưu dạng băm BCrypt, không lưu mật khẩu thật.
- **Thời gian** lưu theo UTC.
- **Tiếng Việt / emoji**: mọi bảng dùng `utf8mb4`. Dialect riêng `MySqlUnicodeDialect` thêm
  `default charset=utf8mb4` vào mọi câu tạo bảng, không phụ thuộc cài đặt MySQL của từng máy.

## 8. File liên quan

| File | Vai trò |
|---|---|
| `model/entity/*.java` | Định nghĩa bảng |
| `config/database/MySqlUnicodeDialect.java` | Bảng luôn dùng utf8mb4 |
| `config/database/DatabaseInitializer.java` | Tạo chỉ mục FULLTEXT, gọi `InitialData` khi database trống |
| `config/database/InitialData.java` | Dữ liệu bắt buộc: vai trò, chủ đề, môn học, lựa chọn "Khác" |
| `resources/application*.properties` | Cấu hình kết nối và `ddl-auto` |
| `backend/storage/documents/` | Nơi lưu **mọi** file tài liệu (Git bỏ qua) |
