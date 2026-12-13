package com.knowledge.app.repository;

import com.knowledge.app.model.entity.UserInterest;
import java.util.List;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/**
 * Truy vấn bảng chủ đề quan tâm của người dùng.
 */
public interface UserInterestRepository extends JpaRepository<UserInterest, Long> {

    @Query("select ui.category.id from UserInterest ui where ui.user.id = :user order by ui.id")
    List<Long> categoryIds(@Param("user") Long user);

    @Modifying
    @Query("delete from UserInterest ui where ui.user.id = :user")
    void removeForUser(@Param("user") Long user);
}
