package com.knowledge.app.service.proposal;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.common.util.JdbcUtils;
import com.knowledge.app.common.util.TextUtils;
import com.knowledge.app.controller.document.SubjectController;
import com.knowledge.app.controller.document.SubjectController.SubjectInfo;
import com.knowledge.app.model.dto.request.proposal.ProposalRequest;
import com.knowledge.app.model.entity.Category;
import com.knowledge.app.model.entity.Institution;
import com.knowledge.app.model.entity.Major;
import com.knowledge.app.model.entity.Subject;
import com.knowledge.app.repository.CategoryRepository;
import com.knowledge.app.repository.InstitutionRepository;
import com.knowledge.app.repository.MajorRepository;
import com.knowledge.app.repository.SubjectRepository;
import com.knowledge.app.service.organization.OrganizationService;
import com.knowledge.app.service.organization.OrganizationService.InstitutionOption;
import com.knowledge.app.service.organization.OrganizationService.MajorOption;

/**
 * Đề xuất thêm trường / ngành / môn học còn thiếu.
 *
 * Người dùng: tìm không thấy thì đề xuất. Mục mới ở trạng thái chờ duyệt (pending), người đề xuất
 * dùng được ngay cho hồ sơ / tài liệu của mình, người khác chưa thấy khi tìm.
 * Trùng tên với mục đã có thì trả về mục đó (không tạo trùng).
 *
 * Admin: duyệt (có thể sửa tên), gộp vào mục đã có, hoặc từ chối (xóa, ai đang chọn thì bỏ chọn).
 */
@Service
public class ProposalService {

    /** Mỗi người tối đa 5 đề xuất chờ duyệt cho mỗi loại, tránh spam. */
    private static final int MAX_PENDING = 5;

    /** Loại đề xuất: tên dùng trong URL -> bảng và cột khóa ngoại trỏ tới bảng đó. */
    public enum Type {
        INSTITUTION("institutions", "institution_id", "trường"),
        MAJOR("majors", "major_id", "ngành"),
        SUBJECT("subjects", "subject_id", "môn học");

        final String table;
        final String column;
        final String label;

        Type(String table, String column, String label) {
            this.table = table;
            this.column = column;
            this.label = label;
        }

        public static Type of(String text) {
            for (Type type : values()) {
                if (type.name().equalsIgnoreCase(text)) {
                    return type;
                }
            }
            throw new ApiException(HttpStatus.NOT_FOUND, "Loại đề xuất không hợp lệ");
        }
    }

    /** Một đề xuất trên trang admin. detail: tỉnh (trường) hoặc chủ đề (môn học). */
    public record ProposalItem(String type, Long id, String name, String detail, String proposer,
            LocalDateTime createdAt, long users, long documents) {
    }

    private final JdbcTemplate jdbcTemplate;
    private final InstitutionRepository institutionRepository;
    private final MajorRepository majorRepository;
    private final SubjectRepository subjectRepository;
    private final CategoryRepository categoryRepository;

    public ProposalService(JdbcTemplate jdbcTemplate, InstitutionRepository institutionRepository,
            MajorRepository majorRepository, SubjectRepository subjectRepository,
            CategoryRepository categoryRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.institutionRepository = institutionRepository;
        this.majorRepository = majorRepository;
        this.subjectRepository = subjectRepository;
        this.categoryRepository = categoryRepository;
    }

    // =========================================================
    // Người dùng đề xuất
    // =========================================================

    @Transactional
    public InstitutionOption proposeInstitution(Long userId, ProposalRequest request) {
        String name = cleanName(request.name());
        Institution existing = sameName(Type.INSTITUTION, name).flatMap(institutionRepository::findById).orElse(null);
        if (existing != null) {
            return OrganizationService.toOption(existing);
        }
        checkLimit(Type.INSTITUTION, userId);

        Institution institution = new Institution();
        institution.setName(name);
        institution.setType("UNIVERSITY");
        institution.setProvince(request.province() == null || request.province().isBlank()
                ? null : request.province().strip());
        institution.setPending(true);
        institution.setProposedBy(userId);
        return OrganizationService.toOption(institutionRepository.save(institution));
    }

    @Transactional
    public MajorOption proposeMajor(Long userId, ProposalRequest request) {
        String name = cleanName(request.name());
        Major existing = sameName(Type.MAJOR, name).flatMap(majorRepository::findById).orElse(null);
        if (existing != null) {
            return OrganizationService.toMajorOption(existing);
        }
        checkLimit(Type.MAJOR, userId);

        Major major = new Major(); // chưa có mã ngành, admin bổ sung sau khi duyệt
        major.setName(name);
        major.setSlug(TextUtils.toSlug(name));
        major.setInitials(TextUtils.initials(name));
        major.setPending(true);
        major.setProposedBy(userId);
        return OrganizationService.toMajorOption(majorRepository.save(major));
    }

    @Transactional
    public SubjectInfo proposeSubject(Long userId, ProposalRequest request) {
        String name = cleanName(request.name());
        Subject existing = sameName(Type.SUBJECT, name).flatMap(subjectRepository::findById).orElse(null);
        if (existing != null) {
            return SubjectController.toInfo(existing);
        }
        if (request.categoryId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Hãy chọn chủ đề trước khi đề xuất môn học");
        }
        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Chủ đề không hợp lệ"));
        checkLimit(Type.SUBJECT, userId);

        Subject subject = new Subject();
        subject.setName(name);
        subject.setSlug(uniqueSlug(name, null));
        subject.setCategory(category);
        subject.setPending(true);
        subject.setProposedBy(userId);
        return SubjectController.toInfo(subjectRepository.save(subject));
    }

    /**
     * Tìm mục trùng tên (không phân biệt hoa thường, dấu; "đ" coi như "d"), ưu tiên mục đã duyệt.
     * VD "dai hoc fpt" trùng "Đại học FPT".
     */
    private Optional<Long> sameName(Type type, String name) {
        String normalized = name.toLowerCase(Locale.ROOT).replace('đ', 'd');
        List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM " + type.table
                + " WHERE REPLACE(LOWER(name), 'đ', 'd') = ? ORDER BY pending LIMIT 1", Long.class, normalized);
        return ids.stream().findFirst();
    }

    private void checkLimit(Type type, Long userId) {
        long pending = JdbcUtils.queryCount(jdbcTemplate,
                "SELECT COUNT(*) FROM " + type.table + " WHERE pending = 1 AND proposed_by = ?", userId);
        if (pending >= MAX_PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Bạn đang có " + MAX_PENDING + " đề xuất " + type.label
                    + " chờ duyệt. Hãy chờ admin duyệt rồi đề xuất tiếp.");
        }
    }

    // =========================================================
    // Admin xử lý
    // =========================================================

    /** Mọi đề xuất đang chờ duyệt, mới nhất trước. */
    public List<ProposalItem> pending() {
        List<ProposalItem> items = new ArrayList<>();
        items.addAll(query(Type.INSTITUTION, "x.province"));
        items.addAll(query(Type.MAJOR, "NULL"));
        items.addAll(query(Type.SUBJECT, "(SELECT c.name FROM categories c WHERE c.id = x.category_id)"));
        items.sort((a, b) -> b.createdAt().compareTo(a.createdAt()));
        return items;
    }

    private List<ProposalItem> query(Type type, String detailSql) {
        String users = type == Type.SUBJECT ? "0"
                : "(SELECT COUNT(*) FROM users u WHERE u." + type.column + " = x.id)";
        return jdbcTemplate.query("SELECT x.id, x.name, x.created_at, " + detailSql + " AS detail, "
                + "COALESCE(p.display_name, p.username) AS proposer, " + users + " AS users, "
                + "(SELECT COUNT(*) FROM documents d WHERE d." + type.column + " = x.id) AS documents "
                + "FROM " + type.table + " x LEFT JOIN users p ON p.id = x.proposed_by WHERE x.pending = 1",
                (rs, i) -> new ProposalItem(type.name(), rs.getLong("id"), rs.getString("name"),
                        rs.getString("detail"), rs.getString("proposer"), JdbcUtils.readTime(rs, "created_at"),
                        rs.getLong("users"), rs.getLong("documents")));
    }

    /** Duyệt đề xuất. newName khác rỗng thì đổi tên trước (sửa chính tả, viết đúng tên chuẩn). */
    @Transactional
    public void approve(Type type, Long id, String newName) {
        ensurePending(type, id);
        String name = newName == null || newName.isBlank() ? null : cleanName(newName);
        switch (type) {
            case INSTITUTION -> {
                Institution institution = institutionRepository.findById(id).orElseThrow();
                if (name != null) {
                    ensureNameFree(type, name, id);
                    institution.setName(name);
                }
                institution.setPending(false);
                institutionRepository.save(institution);
            }
            case MAJOR -> {
                Major major = majorRepository.findById(id).orElseThrow();
                if (name != null) {
                    ensureNameFree(type, name, id);
                    major.setName(name);
                    major.setSlug(TextUtils.toSlug(name));
                    major.setInitials(TextUtils.initials(name));
                }
                major.setPending(false);
                majorRepository.save(major);
            }
            case SUBJECT -> {
                Subject subject = subjectRepository.findById(id).orElseThrow();
                if (name != null) {
                    ensureNameFree(type, name, id);
                    subject.setName(name);
                    subject.setSlug(uniqueSlug(name, id));
                }
                subject.setPending(false);
                subjectRepository.save(subject);
            }
        }
    }

    /** Gộp đề xuất vào mục đã có (trùng tên gọi khác nhau): ai đang chọn đề xuất chuyển sang mục đó. */
    @Transactional
    public void merge(Type type, Long id, Long targetId) {
        ensurePending(type, id);
        if (targetId == null || targetId.equals(id) || JdbcUtils.queryCount(jdbcTemplate,
                "SELECT COUNT(*) FROM " + type.table + " WHERE id = ? AND pending = 0", targetId) == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Hãy chọn " + type.label + " đã có để gộp vào");
        }
        for (String table : tablesReferencing(type)) {
            jdbcTemplate.update("UPDATE " + table + " SET " + type.column + " = ? WHERE " + type.column + " = ?",
                    targetId, id);
        }
        jdbcTemplate.update("DELETE FROM " + type.table + " WHERE id = ?", id);
    }

    /** Từ chối: xóa đề xuất, ai đang chọn thì bỏ chọn (để trống). */
    @Transactional
    public void reject(Type type, Long id) {
        ensurePending(type, id);
        for (String table : tablesReferencing(type)) {
            jdbcTemplate.update("UPDATE " + table + " SET " + type.column + " = NULL WHERE " + type.column + " = ?",
                    id);
        }
        jdbcTemplate.update("DELETE FROM " + type.table + " WHERE id = ?", id);
    }

    // =========================================================
    // Tiện ích
    // =========================================================

    private void ensurePending(Type type, Long id) {
        if (JdbcUtils.queryCount(jdbcTemplate,
                "SELECT COUNT(*) FROM " + type.table + " WHERE id = ? AND pending = 1", id) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đề xuất (có thể đã được xử lý)");
        }
    }

    private void ensureNameFree(Type type, String name, Long id) {
        String normalized = name.toLowerCase(Locale.ROOT).replace('đ', 'd');
        if (JdbcUtils.queryCount(jdbcTemplate, "SELECT COUNT(*) FROM " + type.table
                + " WHERE REPLACE(LOWER(name), 'đ', 'd') = ? AND id <> ?", normalized, id) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Đã có " + type.label + " tên này, hãy dùng Gộp");
        }
    }

    /** Các bảng có cột khóa ngoại trỏ tới loại này (VD users.institution_id, documents.institution_id). */
    private List<String> tablesReferencing(Type type) {
        return jdbcTemplate.queryForList("SELECT table_name FROM information_schema.columns"
                + " WHERE table_schema = DATABASE() AND column_name = ? AND table_name <> ?",
                String.class, type.column, type.table);
    }

    /** Slug môn học không trùng: thêm -2, -3... nếu đã có. */
    private String uniqueSlug(String name, Long exceptId) {
        String base = TextUtils.toSlug(name);
        String slug = base;
        int n = 2;
        while (JdbcUtils.queryCount(jdbcTemplate, "SELECT COUNT(*) FROM subjects WHERE slug = ? AND id <> ?",
                slug, exceptId != null ? exceptId : -1L) > 0) {
            slug = base + "-" + n++;
        }
        return slug;
    }

    /** Bỏ khoảng trắng thừa: "  Đại học   X " -> "Đại học X". */
    private static String cleanName(String name) {
        String clean = name.strip().replaceAll("\\s+", " ");
        if (clean.length() < 3) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tên cần ít nhất 3 ký tự");
        }
        return clean;
    }
}
