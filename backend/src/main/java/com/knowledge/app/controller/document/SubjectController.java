package com.knowledge.app.controller.document;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.common.response.ApiResponse;
import com.knowledge.app.common.util.TextUtils;
import com.knowledge.app.model.entity.Category;
import com.knowledge.app.model.entity.Subject;
import com.knowledge.app.security.user.AccountPrincipal;
import com.knowledge.app.repository.SubjectRepository;

/**
 * API môn học (dùng cho ô tìm môn học ở bộ lọc thư viện và trang đăng tài liệu).
 */
@RestController
public class SubjectController {

    private static final int MAX_LIMIT = 50;

    private final SubjectRepository subjectRepository;

    public SubjectController(SubjectRepository subjectRepository) {
        this.subjectRepository = subjectRepository;
    }

    /** Môn học kèm chủ đề chứa nó (để trang đăng tài liệu tự điền chủ đề). */
    public record SubjectInfo(Long id, String name, Long categoryId, String categoryName, boolean pending) {
    }

    /**
     * Tìm môn học theo tên, không cần gõ dấu. VD: /api/subjects?q=cau truc&limit=20
     * Cách làm: đổi từ khóa thành slug ("cau truc" -> "cau-truc") rồi tìm trong cột slug
     * (slug của môn đã là chữ thường không dấu, VD "cau-truc-du-lieu").
     * Không có q: trả về các môn đầu tiên theo tên.
     * Có categoryId: chỉ tìm môn trong chủ đề đó. VD: /api/subjects?categoryId=2
     */
    @GetMapping("/api/subjects")
    public ApiResponse<List<SubjectInfo>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(defaultValue = "20") int limit,
            @AuthenticationPrincipal AccountPrincipal user) {
        PageRequest page = PageRequest.of(0, Math.max(1, Math.min(limit, MAX_LIMIT)), Sort.by("name"));
        String keyword = q == null ? "" : TextUtils.toSlug(q);

        // Môn đang chờ duyệt chỉ hiện với người đã đề xuất
        List<Subject> subjects = subjectRepository.search(keyword, categoryId, AccountPrincipal.idOf(user), page);

        return ApiResponse.ok(subjects.stream().map(SubjectController::toInfo).toList());
    }

    /** Thông tin một môn học (để hiện tên môn đang chọn). */
    @GetMapping("/api/subjects/{id}")
    public ApiResponse<SubjectInfo> one(@PathVariable Long id) {
        Subject subject = subjectRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy môn học"));
        return ApiResponse.ok(toInfo(subject));
    }

    public static SubjectInfo toInfo(Subject subject) {
        Category category = subject.getCategory();
        return new SubjectInfo(subject.getId(), subject.getName(), category != null ? category.getId() : null,
                category != null ? category.getName() : null, subject.isPending());
    }
}
