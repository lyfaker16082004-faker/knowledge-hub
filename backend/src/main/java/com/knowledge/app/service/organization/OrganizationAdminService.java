package com.knowledge.app.service.organization;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.common.util.TextUtils;
import com.knowledge.app.model.entity.Institution;
import com.knowledge.app.model.entity.Major;
import com.knowledge.app.model.enums.InstitutionType;
import com.knowledge.app.repository.DocumentRepository;
import com.knowledge.app.repository.InstitutionRepository;
import com.knowledge.app.repository.MajorRepository;
import com.knowledge.app.repository.UserRepository;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Admin quản lý danh sách Trường/Tổ chức và Ngành học.
 *
 * Quy tắc quan trọng:
 * - Tên và mã của trường không được trùng; tên và mã của ngành cũng vậy.
 * - Phải luôn còn ít nhất 1 tổ chức loại "OTHER" (Khác).
 * - Không được xoá trường/ngành đang được hồ sơ hoặc tài liệu sử dụng.
 */
@Service
@Transactional
public class OrganizationAdminService {

    private final InstitutionRepository institutionRepository;
    private final MajorRepository majorRepository;
    private final UserRepository userRepository;
    private final DocumentRepository documentRepository;

    public OrganizationAdminService(InstitutionRepository institutionRepository,
            MajorRepository majorRepository,
            UserRepository userRepository,
            DocumentRepository documentRepository) {
        this.institutionRepository = institutionRepository;
        this.majorRepository = majorRepository;
        this.userRepository = userRepository;
        this.documentRepository = documentRepository;
    }

    // ===================== DTO (dữ liệu gửi lên / trả về) =====================

    /** Dữ liệu gửi lên khi tạo / sửa trường. */
    public record InstitutionRequest(
            @NotBlank @Size(max = 255) String name,
            @NotBlank @Pattern(regexp = "UNIVERSITY|COMPANY|OTHER") String type,
            @Pattern(regexp = "^$|^[A-Za-z0-9]{2,10}$", message = "Mã trường gồm 2-10 chữ cái hoặc số") String code,
            @Size(max = 255) String shortName,
            @Size(max = 100) String province) {
    }

    /** Dữ liệu gửi lên khi tạo / sửa ngành. */
    public record MajorRequest(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9]{2,20}$", message = "Mã ngành gồm 2-20 chữ cái hoặc số") String code,
            @NotBlank @Size(max = 255) String name,
            @Size(max = 150) String field) {
    }

    /** Thông tin trường trả về. */
    public record InstitutionInfo(Long id, String name, String type, String code, String shortName,
            String province) {
    }

    /** Thông tin ngành trả về, kèm số người dùng và số tài liệu đang chọn ngành này. */
    public record MajorInfo(Long id, String code, String name, String field, long userCount, long documentCount) {
    }

    // =========================================================
    // TRƯỜNG / TỔ CHỨC
    // =========================================================

    @Transactional(readOnly = true)
    public List<InstitutionInfo> list() {
        List<InstitutionInfo> result = new ArrayList<>();
        for (Institution institution : institutionRepository.findByPendingFalseOrderByNameAsc()) {
            result.add(toInfo(institution));
        }
        return result;
    }

    public InstitutionInfo create(InstitutionRequest request) {
        String name = request.name().trim();
        if (institutionRepository.existsByNameIgnoreCase(name)) {
            throw conflict("Tên trường/tổ chức đã tồn tại");
        }
        String code = normalizeCode(request.code());
        if (code != null && institutionRepository.existsByCodeIgnoreCase(code)) {
            throw conflict("Mã trường đã tồn tại");
        }

        Institution institution = new Institution();
        institution.setName(name);
        institution.setType(request.type());
        institution.setCode(code);
        institution.setShortName(blankToNull(request.shortName()));
        institution.setProvince(blankToNull(request.province()));
        institutionRepository.saveAndFlush(institution);
        return toInfo(institution);
    }

    public InstitutionInfo update(Long id, InstitutionRequest request) {
        Institution institution = findInstitution(id);
        String name = request.name().trim();

        // Tên mới không được trùng với trường khác
        if (institutionRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw conflict("Tên trường/tổ chức đã tồn tại");
        }
        String code = normalizeCode(request.code());
        if (code != null && institutionRepository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw conflict("Mã trường đã tồn tại");
        }

        // Đổi loại trường: không được đổi lựa chọn "Khác" cuối cùng
        if (!institution.getType().equals(request.type())) {
            protectLastOther(institution);
        }

        institution.setName(name);
        institution.setType(request.type());
        institution.setCode(code);
        institution.setShortName(blankToNull(request.shortName()));
        institution.setProvince(blankToNull(request.province()));
        institutionRepository.flush();
        return toInfo(institution);
    }

    public void delete(Long id) {
        Institution institution = findInstitution(id);
        protectLastOther(institution);

        boolean inUse = userRepository.existsByInstitutionId(id)
                || documentRepository.existsByInstitutionId(id);
        if (inUse) {
            throw conflict("Trường đang được hồ sơ hoặc tài liệu sử dụng, chưa thể xóa");
        }

        institutionRepository.delete(institution);
        institutionRepository.flush();
    }

    // =========================================================
    // NGÀNH HỌC
    // =========================================================

    @Transactional(readOnly = true)
    public List<MajorInfo> majors() {
        List<MajorInfo> result = new ArrayList<>();
        for (Major major : majorRepository.findByPendingFalseOrderByNameAsc()) {
            result.add(toInfo(major));
        }
        return result;
    }

    public MajorInfo createMajor(MajorRequest request) {
        String code = request.code().strip().toUpperCase(Locale.ROOT);
        String name = request.name().strip();
        if (majorRepository.existsByCode(code)) {
            throw conflict("Mã ngành đã tồn tại");
        }
        if (majorRepository.existsByNameIgnoreCase(name)) {
            throw conflict("Tên ngành đã tồn tại");
        }

        Major major = new Major();
        fillMajor(major, code, name, request.field());
        majorRepository.saveAndFlush(major);
        return toInfo(major);
    }

    public MajorInfo updateMajor(Long id, MajorRequest request) {
        Major major = findMajor(id);
        String code = request.code().strip().toUpperCase(Locale.ROOT);
        String name = request.name().strip();
        if (majorRepository.existsByCodeAndIdNot(code, id)) {
            throw conflict("Mã ngành đã tồn tại");
        }
        if (majorRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw conflict("Tên ngành đã tồn tại");
        }

        fillMajor(major, code, name, request.field());
        majorRepository.flush();
        return toInfo(major);
    }

    public void deleteMajor(Long id) {
        Major major = findMajor(id);
        if (userRepository.existsByMajorId(id) || documentRepository.existsByMajorId(id)) {
            throw conflict("Ngành đang được hồ sơ hoặc tài liệu sử dụng, chưa thể xóa");
        }
        majorRepository.delete(major);
        majorRepository.flush();
    }

    // =========================================================
    // HÀM HỖ TRỢ
    // =========================================================

    private void fillMajor(Major major, String code, String name, String field) {
        major.setCode(code);
        major.setName(name);
        major.setSlug(TextUtils.toSlug(name)); // tên không dấu để tìm kiếm
        major.setInitials(TextUtils.initials(name)); // viết tắt để tìm kiếm, VD "cntt"
        major.setField(blankToNull(field));
    }

    private Major findMajor(Long id) {
        return majorRepository.findById(id).orElseThrow(() -> notFound("Không tìm thấy ngành học"));
    }

    private MajorInfo toInfo(Major major) {
        return new MajorInfo(major.getId(), major.getCode(), major.getName(), major.getField(),
                userRepository.countByMajorId(major.getId()), documentRepository.countByMajorId(major.getId()));
    }

    /** Không cho xoá / đổi loại tổ chức "Khác" cuối cùng. */
    private void protectLastOther(Institution institution) {
        boolean isOther = InstitutionType.OTHER.is(institution.getType());
        if (isOther && institutionRepository.countByType(InstitutionType.OTHER.name()) <= 1) {
            throw conflict("Cần giữ ít nhất một lựa chọn Khác cho người dùng");
        }
    }

    private Institution findInstitution(Long id) {
        return institutionRepository.findById(id)
                .orElseThrow(() -> notFound("Không tìm thấy trường/tổ chức"));
    }

    private InstitutionInfo toInfo(Institution institution) {
        return new InstitutionInfo(institution.getId(), institution.getName(), institution.getType(),
                institution.getCode(), institution.getShortName(), institution.getProvince());
    }

    /** Mã trường viết hoa; để trống thì lưu null (cột code là UNIQUE nên không lưu chuỗi rỗng). */
    private static String normalizeCode(String code) {
        String value = blankToNull(code);
        return value == null ? null : value.toUpperCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    private ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, message);
    }

    private ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, message);
    }
}
