package com.knowledge.app.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledge.app.model.entity.Document;

/**
 * Truy vấn bảng tài liệu (Document).
 *
 * @EntityGraph: lấy luôn category, author, institution, major trong cùng 1 câu query
 * (tránh lỗi N+1 query khi truy cập các quan hệ này).
 */
public interface DocumentRepository extends JpaRepository<Document, Long>, JpaSpecificationExecutor<Document> {

    /**
     * Tìm tài liệu đã công bố theo bộ lọc.
     * Tham số nào là null (hoặc chuỗi rỗng với access) thì bỏ qua điều kiện đó.
     */
    @EntityGraph(attributePaths = { "category", "author", "institution", "major" })
    @Query("""
            select d from Document d
            where d.status = 'PUBLISHED'
              and d.category.active = true
              and (:category is null or d.category.id = :category)
              and (:institution is null or d.institution.id = :institution)
              and (:major is null or d.major.id = :major)
              and (:access = '' or d.accessType = :access)
              and (lower(d.title) like lower(concat('%', :q, '%'))
                   or lower(d.summary) like lower(concat('%', :q, '%')))
            """)
    Page<Document> catalogue(@Param("q") String query,
            @Param("category") Long category,
            @Param("access") String access,
            @Param("institution") Long institution,
            @Param("major") Long major,
            Pageable page);

    @EntityGraph(attributePaths = { "category", "author", "institution", "major" })
    Optional<Document> findByIdAndStatus(Long id, String status);

    /**
     * Đếm số tài liệu của từng chủ đề.
     * Mỗi dòng kết quả là mảng: [id, tên, slug, số lượng].
     */
    @Query("""
            select d.category.id, d.category.name, d.category.slug, count(d)
            from Document d
            where d.status = 'PUBLISHED' and d.category.active = true
            group by d.category.id, d.category.name, d.category.slug
            order by d.category.name
            """)
    List<Object[]> categoryCounts();

    /**
     * Giống catalogue() nhưng sắp xếp theo số lượt tải kể từ thời điểm "since" (phổ biến nhất lên đầu).
     * countQuery dùng để đếm tổng số kết quả phục vụ phân trang.
     */
    @EntityGraph(attributePaths = { "category", "author", "institution", "major" })
    @Query(value = """
            select d from Document d
            where d.status = 'PUBLISHED'
              and d.category.active = true
              and (:category is null or d.category.id = :category)
              and (:institution is null or d.institution.id = :institution)
              and (:major is null or d.major.id = :major)
              and (:access = '' or d.accessType = :access)
              and (lower(d.title) like lower(concat('%', :q, '%'))
                   or lower(d.summary) like lower(concat('%', :q, '%')))
            order by (select count(dl) from DocumentDownload dl
                      where dl.document = d and dl.createdAt >= :since) desc,
                     d.id desc
            """, countQuery = """
            select count(d) from Document d
            where d.status = 'PUBLISHED'
              and d.category.active = true
              and (:category is null or d.category.id = :category)
              and (:institution is null or d.institution.id = :institution)
              and (:major is null or d.major.id = :major)
              and (:access = '' or d.accessType = :access)
              and (lower(d.title) like lower(concat('%', :q, '%'))
                   or lower(d.summary) like lower(concat('%', :q, '%')))
            """)
    Page<Document> popular(@Param("q") String q,
            @Param("category") Long category,
            @Param("access") String access,
            @Param("institution") Long institution,
            @Param("major") Long major,
            @Param("since") LocalDateTime since,
            Pageable page);

    /** Đếm tổng số tài liệu đã công bố. */
    @Query("select count(d) from Document d where d.status = 'PUBLISHED' and d.category.active = true")
    long countPublished();

    /** Đếm số tài liệu miễn phí đã công bố. */
    @Query("""
            select count(d) from Document d
            where d.status = 'PUBLISHED' and d.category.active = true and d.accessType = 'FREE'
            """)
    long countFree();

    boolean existsByInstitutionId(Long institutionId);

    boolean existsByMajorId(Long majorId);

    long countByMajorId(Long majorId);
}
