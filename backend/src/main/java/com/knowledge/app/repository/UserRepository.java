package com.knowledge.app.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledge.app.model.entity.User;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsernameIgnoreCase(String username);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    /** Admin tìm tài khoản theo username hoặc email. */
    @Query("""
            select u from User u
            where (lower(u.username) like lower(concat('%', :q, '%'))
                   or lower(u.email) like lower(concat('%', :q, '%')))
              and (:proOnly = false or u.proUntil > :now)
            """)
    Page<User> search(@Param("q") String query, @Param("proOnly") boolean proOnly,
            @Param("now") LocalDateTime now, Pageable pageable);

    /** Số tài khoản Pro còn hạn. */
    long countByProUntilAfter(LocalDateTime now);

    /** Tìm người dùng kèm luôn trường / khoa (tránh truy vấn thêm khi đọc tên trường, tên khoa). */
    @EntityGraph(attributePaths = { "institution", "faculty" })
    @Query("select u from User u where u.id = :id")
    Optional<User> findWithOrganization(@Param("id") Long id);

    /** Đếm số người còn dùng một ảnh đại diện (để biết có xoá file ảnh cũ được không). */
    long countByAvatarUrl(String avatarUrl);

    /** Trường / khoa đang có người dùng chọn thì không cho xoá. */
    boolean existsByInstitutionId(Long institutionId);

    boolean existsByFacultyId(Long facultyId);
}
