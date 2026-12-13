package com.knowledge.app.config.database;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.util.TextUtils;
import com.knowledge.app.model.entity.Category;
import com.knowledge.app.model.entity.Institution;
import com.knowledge.app.model.entity.Role;
import com.knowledge.app.repository.CategoryRepository;
import com.knowledge.app.repository.InstitutionRepository;
import com.knowledge.app.repository.RoleRepository;

/**
 * Dữ liệu bắt buộc phải có để web chạy được, tự thêm khi database còn TRỐNG:
 *   - 3 vai trò ADMIN / MODERATOR / USER (thiếu thì không đăng ký được)
 *   - Chủ đề "Khác" (các chủ đề, môn học khác lưu trong database, admin quản lý ở trang Danh mục)
 *   - Lựa chọn "Khác" cho trường (danh sách trường và ngành nạp từ file CSV)
 *
 * Hibernate chỉ tạo bảng rỗng; class này dùng chính các entity + repository để thêm dòng,
 * nên không cần file SQL nào. Sau đó admin thêm/sửa trong trang Quản trị → Danh mục.
 *
 * Được gọi từ DatabaseInitializer. @Transactional: lỗi giữa chừng thì huỷ hết, không để dữ liệu dở dang.
 */
@Component
public class InitialData {

    private final RoleRepository roleRepository;
    private final CategoryRepository categoryRepository;
    private final InstitutionRepository institutionRepository;

    public InitialData(RoleRepository roleRepository, CategoryRepository categoryRepository,
            InstitutionRepository institutionRepository) {
        this.roleRepository = roleRepository;
        this.categoryRepository = categoryRepository;
        this.institutionRepository = institutionRepository;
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

        // ----- Chủ đề "Khác" (thiếu thì không đăng được tài liệu). Chủ đề, môn học khác admin thêm trong trang Danh mục -----
        addCategory("Khác", 999);

        // ----- Lựa chọn "Khác" cho người đi làm / tự do -----
        // (Danh sách trường và ngành được nạp từ file CSV: xem InstitutionCatalogLoader, MajorCatalogLoader)
        addInstitution("Khác", "OTHER");

        return true;
    }

    // ===================== Hàm phụ: tạo entity rồi save =====================

    private void addRole(String name, String description) {
        Role role = new Role();
        role.setName(name);
        role.setDescription(description);
        roleRepository.save(role);
    }

    private void addCategory(String name, int sortOrder) {
        Category category = new Category();
        category.setName(name);
        category.setSlug(TextUtils.toSlug(name));
        category.setSortOrder(sortOrder);
        category.setActive(true);
        categoryRepository.save(category);
    }

    private Institution addInstitution(String name, String type) {
        Institution institution = new Institution();
        institution.setName(name);
        institution.setType(type);
        return institutionRepository.save(institution);
    }
}
