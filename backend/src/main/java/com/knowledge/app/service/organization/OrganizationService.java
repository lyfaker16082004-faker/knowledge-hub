package com.knowledge.app.service.organization;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.common.util.TextUtils;
import com.knowledge.app.model.dto.response.user.OrganizationInfo;
import com.knowledge.app.model.entity.Institution;
import com.knowledge.app.model.entity.Major;
import com.knowledge.app.repository.InstitutionRepository;
import com.knowledge.app.repository.MajorRepository;

/**
 * Kiểm tra và tra cứu trường / ngành học.
 */
@Service
@Transactional(readOnly = true)
public class OrganizationService {

    private final InstitutionRepository institutionRepository;
    private final MajorRepository majorRepository;
    private final JdbcTemplate jdbcTemplate;

    public OrganizationService(InstitutionRepository institutionRepository, MajorRepository majorRepository,
            JdbcTemplate jdbcTemplate) {
        this.institutionRepository = institutionRepository;
        this.majorRepository = majorRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Kết quả: trường và ngành đã được kiểm tra (có thể null). */
    public record Selection(Institution institution, Major major) {
    }

    /** Một ngành trong kết quả tìm kiếm / ô chọn ngành. */
    public record MajorOption(Long id, String code, String name, String field, boolean pending) {
    }

    /** Một trường trong kết quả tìm kiếm / ô chọn trường. */
    public record InstitutionOption(Long id, String name, String type, String code, String shortName,
            String province, boolean pending) {
    }

    private static final int MAX_LIMIT = 50;
    private static final int MAX_WORDS = 6;

    /**
     * Tìm trường theo từ khóa: mỗi từ phải xuất hiện trong tên, tên viết tắt, mã hoặc tỉnh/thành.
     * - Không phân biệt hoa thường, không phân biệt dấu (collation utf8mb4_unicode_ci),
     *   riêng "đ" được đổi thành "d" ở cả hai phía vì collation coi "đ" khác "d".
     * - Xếp hạng: trùng mã > tên bắt đầu bằng từ khóa > tên viết tắt chứa từ khóa > còn lại.
     * - Không có từ khóa: lựa chọn "Khác" lên đầu, sau đó theo tên.
     */
    public List<InstitutionOption> search(String keyword, int limit, Long userId) {
        int size = Math.max(1, Math.min(limit, MAX_LIMIT));
        String text = keyword == null ? "" : keyword.strip();
        String haystack = "REPLACE(LOWER(CONCAT_WS(' ', name, IFNULL(short_name, ''), IFNULL(code, ''),"
                + " IFNULL(province, ''))), 'đ', 'd')";

        StringBuilder sql = new StringBuilder(
                "SELECT id, name, type, code, short_name, province, pending FROM institutions"
                        + " WHERE (pending = 0 OR proposed_by = ?)"); // trường chờ duyệt: chỉ người đề xuất thấy
        List<Object> params = new ArrayList<>();
        params.add(userId);

        if (text.isEmpty()) {
            sql.append(" ORDER BY (type = 'OTHER') DESC, name");
        } else {
            String[] words = normalize(text).split("\\s+");
            for (int i = 0; i < Math.min(words.length, MAX_WORDS); i++) {
                sql.append(" AND ");
                sql.append(haystack).append(" LIKE ? ESCAPE '!'");
                params.add("%" + TextUtils.escapeLike(words[i]) + "%");
            }
            String whole = normalize(text);
            sql.append(" ORDER BY CASE")
                    .append(" WHEN LOWER(code) = ? THEN 0")
                    .append(" WHEN REPLACE(LOWER(name), 'đ', 'd') LIKE ? ESCAPE '!' THEN 1")
                    .append(" WHEN REPLACE(LOWER(IFNULL(short_name, '')), 'đ', 'd') LIKE ? ESCAPE '!' THEN 2")
                    .append(" ELSE 3 END, (type = 'OTHER'), name");
            params.add(whole);
            params.add(TextUtils.escapeLike(whole) + "%");
            params.add("%" + TextUtils.escapeLike(whole) + "%");
        }
        sql.append(" LIMIT ?");
        params.add(size);

        return jdbcTemplate.query(sql.toString(), (rs, row) -> new InstitutionOption(
                rs.getLong("id"), rs.getString("name"), rs.getString("type"), rs.getString("code"),
                rs.getString("short_name"), rs.getString("province"), rs.getBoolean("pending")),
                params.toArray());
    }

    /** Thông tin một trường (dùng để hiện tên trường đang chọn trong ô tìm kiếm). */
    public InstitutionOption option(Long id) {
        Institution institution = institutionRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy trường/tổ chức"));
        return toOption(institution);
    }

    public static InstitutionOption toOption(Institution institution) {
        return new InstitutionOption(institution.getId(), institution.getName(), institution.getType(),
                institution.getCode(), institution.getShortName(), institution.getProvince(),
                institution.isPending());
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('đ', 'd').replace('Đ', 'd');
    }

    /**
     * Kiểm tra trường và ngành người dùng chọn có tồn tại không.
     * Ngành dùng chung cho mọi trường nên chọn riêng ngành (không chọn trường) cũng được.
     */
    public Selection resolve(Long institutionId, Long majorId) {
        Institution institution = null;
        if (institutionId != null) {
            institution = institutionRepository.findById(institutionId)
                    .orElseThrow(() -> invalid("Trường/tổ chức không tồn tại"));
        }

        Major major = null;
        if (majorId != null) {
            major = majorRepository.findById(majorId)
                    .orElseThrow(() -> invalid("Ngành học không tồn tại"));
        }

        return new Selection(institution, major);
    }

    /** Chuyển trường/ngành sang DTO. Không chọn gì thì trả về null. */
    public OrganizationInfo info(Institution institution, Major major) {
        if (institution == null && major == null) {
            return null;
        }
        return new OrganizationInfo(
                institution != null ? institution.getId() : null,
                institution != null ? institution.getName() : null,
                institution != null ? institution.getType() : null,
                major != null ? major.getId() : null,
                major != null ? major.getName() : null);
    }

    /**
     * Tìm ngành theo tên (không cần gõ dấu) hoặc mã ngành. VD: "cong nghe", "7480".
     * Không có từ khóa: trả về các ngành đầu tiên theo tên.
     */
    public List<MajorOption> searchMajors(String keyword, int limit, Long userId) {
        PageRequest page = PageRequest.of(0, Math.max(1, Math.min(limit, MAX_LIMIT)), Sort.by("name"));
        String text = keyword == null ? "" : keyword.strip();

        String code = text.replaceAll("[^A-Za-z0-9]", ""); // mã ngành chỉ có chữ và số
        List<Major> majors = majorRepository.search(TextUtils.toSlug(text), code, userId, page);

        return majors.stream().map(OrganizationService::toMajorOption).toList();
    }

    /** Thông tin một ngành (để hiện tên ngành đang chọn). */
    public MajorOption majorOption(Long id) {
        Major major = majorRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy ngành học"));
        return toMajorOption(major);
    }

    public static MajorOption toMajorOption(Major major) {
        return new MajorOption(major.getId(), major.getCode(), major.getName(), major.getField(),
                major.isPending());
    }

    private ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }
}
