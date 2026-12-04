package com.knowledge.app.service.user;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.model.dto.request.user.UpdateProfileRequest;
import com.knowledge.app.model.dto.response.user.OrganizationInfo;
import com.knowledge.app.model.entity.User;
import com.knowledge.app.repository.UserRepository;
import com.knowledge.app.service.organization.OrganizationService;

/**
 * Quản lý hồ sơ cá nhân: tên hiển thị, giới thiệu, ảnh đại diện, trường/khoa.
 * Các thông tin này nằm ngay trong bảng users (xem entity User, phần "Hồ sơ").
 */
@Service
@Transactional(readOnly = true)
public class ProfileService {

    private final UserRepository userRepository;
    private final OrganizationService organizationService;
    private final AvatarStorage avatarStorage;

    public ProfileService(UserRepository userRepository,
            OrganizationService organizationService,
            AvatarStorage avatarStorage) {
        this.userRepository = userRepository;
        this.organizationService = organizationService;
        this.avatarStorage = avatarStorage;
    }

    /** Thông tin cơ bản của hồ sơ. */
    public record ProfileDetails(String displayName, String bio, String avatarUrl) {
    }

    /** Lấy thông tin hồ sơ. */
    public ProfileDetails details(Long userId) {
        User user = findUser(userId);
        return new ProfileDetails(user.getDisplayName(), user.getBio(), user.getAvatarUrl());
    }

    /** Lấy thông tin trường/khoa trong hồ sơ (null nếu chưa chọn). */
    public OrganizationInfo organization(Long userId) {
        User user = userRepository.findWithOrganization(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản"));
        if (user.getInstitution() == null) {
            return null;
        }
        return organizationService.info(user.getInstitution(), user.getFaculty());
    }

    /** Kiểm tra trường/khoa có hợp lệ không (ném lỗi nếu sai). */
    public void validateOrganization(Long institutionId, Long facultyId) {
        organizationService.resolve(institutionId, facultyId);
    }

    /**
     * Cập nhật ảnh đại diện.
     * Ảnh cũ chỉ bị xoá nếu không còn ai dùng nó.
     */
    @Transactional
    public void avatar(Long userId, MultipartFile file) {
        User user = findUser(userId);
        String oldAvatarUrl = user.getAvatarUrl();

        user.setAvatarUrl(avatarStorage.save(file));
        userRepository.saveAndFlush(user);

        if (oldAvatarUrl != null && userRepository.countByAvatarUrl(oldAvatarUrl) == 0) {
            avatarStorage.deleteAfterCommit(oldAvatarUrl);
        }
    }

    /**
     * Cập nhật hồ sơ. Trường nào null (displayName, bio) thì giữ nguyên giá trị cũ.
     */
    @Transactional
    public void update(Long userId, UpdateProfileRequest request) {
        OrganizationService.Selection organization = organizationService.resolve(request.institutionId(),
                request.facultyId());

        User user = findUser(userId);
        if (request.displayName() != null) {
            user.setDisplayName(request.displayName());
        }
        if (request.bio() != null) {
            user.setBio(request.bio());
        }
        user.setInstitution(organization.institution());
        user.setFaculty(organization.faculty());

        userRepository.saveAndFlush(user);
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản"));
    }
}
