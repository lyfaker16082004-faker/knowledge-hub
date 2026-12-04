package com.knowledge.app.config.database;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.model.entity.Category;
import com.knowledge.app.model.entity.Faculty;
import com.knowledge.app.model.entity.Institution;
import com.knowledge.app.model.entity.Role;
import com.knowledge.app.model.entity.Subject;
import com.knowledge.app.repository.CategoryRepository;
import com.knowledge.app.repository.FacultyRepository;
import com.knowledge.app.repository.InstitutionRepository;
import com.knowledge.app.repository.RoleRepository;
import com.knowledge.app.repository.SubjectRepository;

/**
 * Dữ liệu bắt buộc phải có để web chạy được, tự thêm khi database còn TRỐNG:
 *   - 3 vai trò ADMIN / MODERATOR / USER (thiếu thì không đăng ký được)
 *   - Chủ đề, môn học (thiếu thì không đăng tài liệu / bài viết được)
 *   - Trường và khoa mẫu (cho ô chọn khi đăng ký / sửa hồ sơ)
 *
 * Hibernate chỉ tạo bảng rỗng; class này dùng chính các entity + repository để thêm dòng,
 * nên không cần file SQL nào. Muốn thêm chủ đề / trường mặc định thì sửa ngay trong file này.
 *
 * Được gọi từ DatabaseInitializer. @Transactional: lỗi giữa chừng thì huỷ hết, không để dữ liệu dở dang.
 */
@Component
public class InitialData {

    private final RoleRepository roleRepository;
    private final CategoryRepository categoryRepository;
    private final SubjectRepository subjectRepository;
    private final InstitutionRepository institutionRepository;
    private final FacultyRepository facultyRepository;

    public InitialData(RoleRepository roleRepository, CategoryRepository categoryRepository,
            SubjectRepository subjectRepository, InstitutionRepository institutionRepository,
            FacultyRepository facultyRepository) {
        this.roleRepository = roleRepository;
        this.categoryRepository = categoryRepository;
        this.subjectRepository = subjectRepository;
        this.institutionRepository = institutionRepository;
        this.facultyRepository = facultyRepository;
    }

    /** @return true nếu vừa thêm dữ liệu, false nếu database đã có sẵn (bỏ qua). */
    @Transactional
    public boolean addIfEmpty() {
        if (roleRepository.count() > 0) {
            return false; // đã có dữ liệu -> không làm gì, tránh nhân đôi
        }

        // ----- Vai trò -----
        addRole("ADMIN", "System administrator");
        addRole("MODERATOR", "Content moderator");
        addRole("USER", "Registered member");

        // ----- Chủ đề ("Khác" có sortOrder lớn để luôn nằm cuối) -----
        addCategory("Lập trình Java", "java-spring", 0);
        addCategory("Cơ sở dữ liệu", "database", 0);
        addCategory("Frontend", "frontend", 0);
        addCategory("Kỹ năng học tập", "study", 0);
        addCategory("Khác", "khac", 999);

        // ----- Môn học -----
        addSubject("Lập trình Java", "lap-trinh-java");
        addSubject("Cơ sở dữ liệu", "co-so-du-lieu");
        addSubject("Học máy", "hoc-may");
        addSubject("Công nghệ phần mềm", "cong-nghe-phan-mem");

        // ----- Trường và khoa (mỗi trường đại học có 2 khoa mẫu) -----
        for (String name : new String[] { "Đại học Bách Khoa Hà Nội", "Đại học FPT" }) {
            Institution university = addInstitution(name, "UNIVERSITY");
            addFaculty(university, "Khoa CNTT");
            addFaculty(university, "Khoa Kinh tế");
        }
        addInstitution("Khác", "OTHER"); // "Khác" không có khoa

        return true;
    }

    // ===================== Hàm phụ: tạo entity rồi save =====================

    private void addRole(String name, String description) {
        Role role = new Role();
        role.setName(name);
        role.setDescription(description);
        roleRepository.save(role);
    }

    private void addCategory(String name, String slug, int sortOrder) {
        Category category = new Category();
        category.setName(name);
        category.setSlug(slug);
        category.setSortOrder(sortOrder);
        category.setActive(true);
        categoryRepository.save(category);
    }

    private void addSubject(String name, String slug) {
        Subject subject = new Subject();
        subject.setName(name);
        subject.setSlug(slug);
        subjectRepository.save(subject);
    }

    private Institution addInstitution(String name, String type) {
        Institution institution = new Institution();
        institution.setName(name);
        institution.setType(type);
        return institutionRepository.save(institution);
    }

    private void addFaculty(Institution institution, String name) {
        Faculty faculty = new Faculty();
        faculty.setInstitution(institution);
        faculty.setName(name);
        facultyRepository.save(faculty);
    }
}
