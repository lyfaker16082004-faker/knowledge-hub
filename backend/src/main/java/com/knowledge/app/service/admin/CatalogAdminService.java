package com.knowledge.app.service.admin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.common.response.PageResponse;
import com.knowledge.app.common.util.JdbcUtils;
import com.knowledge.app.common.util.TextUtils;
import com.knowledge.app.model.dto.request.catalog.CategoryRequest;
import com.knowledge.app.model.dto.request.catalog.SubjectRequest;
import com.knowledge.app.model.dto.response.catalog.AdminCategoryItem;
import com.knowledge.app.model.dto.response.catalog.AdminSubjectItem;
import com.knowledge.app.model.dto.response.catalog.AdminTagItem;
import com.knowledge.app.model.entity.Category;
import com.knowledge.app.model.entity.Subject;
import com.knowledge.app.model.entity.Tag;
import com.knowledge.app.repository.CategoryRepository;
import com.knowledge.app.repository.SubjectRepository;
import com.knowledge.app.repository.TagRepository;

/**
 * Admin quản lý danh mục dùng chung:
 * - Chủ đề (categories): dùng cho cả tài liệu và bài viết. Thêm, sửa, ẩn/hiện, sắp xếp.
 * - Môn học (subjects): mỗi môn thuộc một chủ đề. Thêm, sửa, đổi chủ đề, xóa (chỉ xóa được khi chưa tài liệu nào dùng).
 * - Thẻ (tags): thêm thẻ, xem thẻ dùng nhiều, gộp thẻ trùng, xóa thẻ rác.
 */
@Service
@Transactional(readOnly = true)
public class CatalogAdminService {

    private final JdbcTemplate jdbcTemplate;
    private final CategoryRepository categoryRepository;
    private final SubjectRepository subjectRepository;
    private final TagRepository tagRepository;

    public CatalogAdminService(JdbcTemplate jdbcTemplate, CategoryRepository categoryRepository,
            SubjectRepository subjectRepository, TagRepository tagRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.categoryRepository = categoryRepository;
        this.subjectRepository = subjectRepository;
        this.tagRepository = tagRepository;
    }

    // =========================================================
    // Chủ đề
    // =========================================================

    /** Mọi chủ đề (cả chủ đề đang ẩn) theo thứ tự hiển thị. */
    public List<AdminCategoryItem> categories() {
        return jdbcTemplate.query("""
                SELECT c.id, c.name, c.slug, c.description, c.sort_order, c.active,
                       (SELECT COUNT(*) FROM subjects s WHERE s.category_id = c.id) AS subjects,
                       (SELECT COUNT(*) FROM documents d WHERE d.category_id = c.id) AS documents,
                       (SELECT COUNT(*) FROM posts p WHERE p.category_id = c.id) AS posts
                FROM categories c ORDER BY c.sort_order, c.name""",
                (rs, i) -> new AdminCategoryItem(rs.getLong("id"), rs.getString("name"), rs.getString("slug"),
                        rs.getString("description"), rs.getInt("sort_order"), rs.getBoolean("active"),
                        rs.getLong("subjects"), rs.getLong("documents"), rs.getLong("posts")));
    }

    /** Thêm chủ đề, xếp cuối danh sách (trước "Khác" nếu có thứ tự 999). */
    @Transactional
    public void createCategory(CategoryRequest request) {
        String name = request.name().trim();
        String slug = uniqueSlug(name, "categories", null);
        ensureCategoryNameFree(name, null);
        Integer max = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(sort_order), 0) FROM categories WHERE sort_order < 999", Integer.class);

        Category category = new Category();
        category.setName(name);
        category.setSlug(slug);
        category.setDescription(blankToNull(request.description()));
        category.setSortOrder((max != null ? max : 0) + 1);
        category.setActive(request.active() == null || request.active());
        categoryRepository.save(category);
    }

    /** Sửa tên, mô tả, ẩn/hiện. Slug giữ nguyên để không làm hỏng đường dẫn cũ. */
    @Transactional
    public void updateCategory(Long id, CategoryRequest request) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy chủ đề"));
        String name = request.name().trim();
        ensureCategoryNameFree(name, id);
        category.setName(name);
        category.setDescription(blankToNull(request.description()));
        if (request.active() != null) {
            category.setActive(request.active());
        }
        categoryRepository.save(category);
    }

    /** Sắp xếp lại: ids là thứ tự mới từ trên xuống, phải gồm đủ mọi chủ đề. */
    @Transactional
    public void reorderCategories(List<Long> ids) {
        List<Category> all = categoryRepository.findAll();
        if (ids.size() != all.size() || new HashSet<>(ids).size() != ids.size()
                || !new HashSet<>(ids).equals(new HashSet<>(all.stream().map(Category::getId).toList()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách chủ đề không khớp, hãy tải lại trang");
        }
        for (Category category : all) {
            category.setSortOrder(ids.indexOf(category.getId()) + 1);
        }
        categoryRepository.saveAll(all);
    }

    private void ensureCategoryNameFree(String name, Long exceptId) {
        long n = JdbcUtils.queryCount(jdbcTemplate, "SELECT COUNT(*) FROM categories WHERE name = ? AND id <> ?",
                name, exceptId != null ? exceptId : -1L);
        if (n > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Đã có chủ đề tên này");
        }
    }

    // =========================================================
    // Môn học
    // =========================================================

    public List<AdminSubjectItem> subjects() {
        return jdbcTemplate.query("""
                SELECT s.id, s.name, s.slug, s.category_id, c.name AS category_name,
                       (SELECT COUNT(*) FROM documents d WHERE d.subject_id = s.id) AS documents
                FROM subjects s LEFT JOIN categories c ON c.id = s.category_id
                WHERE s.pending = 0
                ORDER BY c.sort_order, s.name""",
                (rs, i) -> new AdminSubjectItem(rs.getLong("id"), rs.getString("name"), rs.getString("slug"),
                        rs.getObject("category_id", Long.class), rs.getString("category_name"),
                        rs.getLong("documents")));
    }

    @Transactional
    public void createSubject(SubjectRequest request) {
        String name = request.name().trim();
        ensureSubjectNameFree(name, null);
        Subject subject = new Subject();
        subject.setName(name);
        subject.setSlug(uniqueSlug(name, "subjects", null));
        subject.setCategory(findCategory(request.categoryId()));
        subjectRepository.save(subject);
    }

    @Transactional
    public void updateSubject(Long id, SubjectRequest request) {
        Subject subject = subjectRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy môn học"));
        String name = request.name().trim();
        ensureSubjectNameFree(name, id);
        Category category = findCategory(request.categoryId());
        subject.setName(name);
        subject.setSlug(uniqueSlug(name, "subjects", id));
        subject.setCategory(category);
        subjectRepository.save(subject);
        // Tài liệu của môn này chuyển theo chủ đề mới của môn
        jdbcTemplate.update("UPDATE documents SET category_id = ? WHERE subject_id = ?", category.getId(), id);
    }

    /** Xóa môn học. Còn tài liệu dùng thì không cho xóa (tránh mất dữ liệu). */
    @Transactional
    public void deleteSubject(Long id) {
        Subject subject = subjectRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy môn học"));
        long used = JdbcUtils.queryCount(jdbcTemplate, "SELECT COUNT(*) FROM documents WHERE subject_id = ?", id);
        if (used > 0) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Còn " + used + " tài liệu thuộc môn này. Hãy đổi môn cho các tài liệu đó trước.");
        }
        subjectRepository.delete(subject);
    }

    private Category findCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Chủ đề không hợp lệ"));
    }

    private void ensureSubjectNameFree(String name, Long exceptId) {
        long n = JdbcUtils.queryCount(jdbcTemplate, "SELECT COUNT(*) FROM subjects WHERE name = ? AND id <> ?",
                name, exceptId != null ? exceptId : -1L);
        if (n > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Đã có môn học tên này");
        }
    }

    // =========================================================
    // Thẻ
    // =========================================================

    /**
     * Danh sách thẻ, dùng nhiều nhất trước.
     *
     * @param unused true = chỉ lấy thẻ không còn bài viết/tài liệu nào dùng (thẻ rác)
     */
    public PageResponse<AdminTagItem> tags(String keyword, boolean unused, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (!keyword.isBlank()) {
            String pattern = "%" + TextUtils.escapeLike(keyword.trim().toLowerCase(Locale.ROOT)) + "%";
            where.append(" AND (LOWER(t.name) LIKE ? ESCAPE '!' OR t.slug LIKE ? ESCAPE '!')");
            params.add(pattern);
            params.add("%" + TextUtils.escapeLike(TextUtils.toSlug(keyword)) + "%");
        }
        String from = """
                FROM (SELECT t.id, t.name, t.slug,
                             (SELECT COUNT(*) FROM post_tags pt WHERE pt.tag_id = t.id) AS posts,
                             (SELECT COUNT(*) FROM document_tags dt WHERE dt.tag_id = t.id) AS documents
                      FROM tags t""" + where + ") x" + (unused ? " WHERE x.posts + x.documents = 0" : "");

        long total = JdbcUtils.queryCount(jdbcTemplate, "SELECT COUNT(*)" + from, params.toArray());
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(size);
        pageParams.add((long) page * size);
        List<AdminTagItem> rows = jdbcTemplate.query(
                "SELECT x.*" + from + " ORDER BY x.posts + x.documents DESC, x.name LIMIT ? OFFSET ?",
                (rs, i) -> new AdminTagItem(rs.getLong("id"), rs.getString("name"), rs.getString("slug"),
                        rs.getLong("posts"), rs.getLong("documents"), rs.getLong("posts") + rs.getLong("documents")),
                pageParams.toArray());
        return new PageResponse<>(rows, total, (int) Math.ceil(total / (double) size), page, size);
    }

    /** Thêm thẻ mới (bỏ dấu # ở đầu). Trùng tên thẻ đã có (không phân biệt hoa thường) thì báo lỗi. */
    @Transactional
    public void createTag(String rawName) {
        String name = rawName.trim().replaceFirst("^#+", "").trim();
        if (name.isEmpty() || name.length() > 80) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tên thẻ cần từ 1 đến 80 ký tự");
        }
        if (tagRepository.findByNameIgnoreCase(name).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Đã có thẻ “" + name + "”");
        }
        Tag tag = new Tag();
        tag.setName(name);
        tag.setSlug(uniqueSlug(name, "tags", null));
        tagRepository.save(tag);
    }

    /**
     * Gộp thẻ nguồn vào thẻ đích: bài viết/tài liệu đang gắn thẻ nguồn sẽ gắn thẻ đích
     * (bỏ qua chỗ đã có sẵn thẻ đích để không bị trùng), rồi xóa thẻ nguồn.
     */
    @Transactional
    public void mergeTag(Long sourceId, Long targetId) {
        if (sourceId.equals(targetId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Hãy chọn thẻ đích khác thẻ đang gộp");
        }
        Tag source = findTag(sourceId);
        findTag(targetId);
        // UPDATE IGNORE bỏ qua dòng nào sẽ trùng (post_id, tag_id); các dòng còn sót lại bị xóa ngay sau đó
        jdbcTemplate.update("UPDATE IGNORE post_tags SET tag_id = ? WHERE tag_id = ?", targetId, sourceId);
        jdbcTemplate.update("UPDATE IGNORE document_tags SET tag_id = ? WHERE tag_id = ?", targetId, sourceId);
        deleteTagRows(source.getId());
    }

    /** Xóa thẻ và gỡ thẻ khỏi mọi bài viết, tài liệu. Nội dung bài viết/tài liệu giữ nguyên. */
    @Transactional
    public void deleteTag(Long id) {
        deleteTagRows(findTag(id).getId());
    }

    private void deleteTagRows(Long id) {
        jdbcTemplate.update("DELETE FROM post_tags WHERE tag_id = ?", id);
        jdbcTemplate.update("DELETE FROM document_tags WHERE tag_id = ?", id);
        jdbcTemplate.update("DELETE FROM tags WHERE id = ?", id);
    }

    private Tag findTag(Long id) {
        return tagRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thẻ"));
    }

    // =========================================================
    // Tiện ích
    // =========================================================

    /** Slug không trùng trong bảng: thêm -2, -3... nếu đã có. */
    private String uniqueSlug(String name, String table, Long exceptId) {
        String base = TextUtils.toSlug(name);
        if (base.isEmpty()) {
            base = "muc";
        }
        String slug = base;
        int n = 2;
        while (JdbcUtils.queryCount(jdbcTemplate, "SELECT COUNT(*) FROM " + table + " WHERE slug = ? AND id <> ?",
                slug, exceptId != null ? exceptId : -1L) > 0) {
            slug = base + "-" + n++;
        }
        return slug;
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
