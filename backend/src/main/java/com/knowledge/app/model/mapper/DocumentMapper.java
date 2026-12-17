package com.knowledge.app.model.mapper;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.knowledge.app.common.util.TextUtils;
import com.knowledge.app.model.dto.response.document.DocumentSummary;
import com.knowledge.app.model.dto.response.document.ManagedDocument;
import com.knowledge.app.model.entity.Document;
import com.knowledge.app.model.entity.DocumentFile;
import com.knowledge.app.model.entity.Tag;
import com.knowledge.app.repository.DocumentDownloadRepository;
import com.knowledge.app.repository.DocumentFileRepository;
import com.knowledge.app.repository.DocumentViewRepository;

/**
 * Chuyển entity Document sang các DTO trả về cho frontend.
 *
 * Là một @Component (không phải class static) vì cần truy vấn thêm
 * số lượt tải, lượt xem và định dạng file từ database.
 */
@Component
public class DocumentMapper {

    private final DocumentFileRepository documentFileRepository;
    private final DocumentDownloadRepository documentDownloadRepository;
    private final DocumentViewRepository documentViewRepository;

    public DocumentMapper(DocumentFileRepository documentFileRepository,
            DocumentDownloadRepository documentDownloadRepository,
            DocumentViewRepository documentViewRepository) {
        this.documentFileRepository = documentFileRepository;
        this.documentDownloadRepository = documentDownloadRepository;
        this.documentViewRepository = documentViewRepository;
    }

    /** Document -> DocumentSummary (thông tin tóm tắt). */
    public DocumentSummary toSummary(Document document) {
        // Thông tin trường
        Long institutionId = null;
        String institutionName = null;
        if (document.getInstitution() != null) {
            institutionId = document.getInstitution().getId();
            institutionName = document.getInstitution().getName();
        }

        // Thông tin ngành
        Long majorId = null;
        String majorName = null;
        if (document.getMajor() != null) {
            majorId = document.getMajor().getId();
            majorName = document.getMajor().getName();
        }

        // Thông tin môn học
        Long subjectId = null;
        String subjectName = null;
        if (document.getSubject() != null) {
            subjectId = document.getSubject().getId();
            subjectName = document.getSubject().getName();
        }

        // Danh sách tên nhãn, sắp xếp theo bảng chữ cái
        List<String> tagNames = new ArrayList<>();
        for (Tag tag : document.getTags()) {
            tagNames.add(tag.getName());
        }
        tagNames.sort(null);

        long downloadCount = documentDownloadRepository.countByDocumentId(document.getId());
        long viewCount = documentViewRepository.countByDocumentId(document.getId());

        return new DocumentSummary(
                document.getId(),
                document.getSlug(),
                document.getTitle(),
                document.getSummary(),
                document.getCategory().getId(),
                document.getCategory().getName(),
                document.getAccessType(),
                document.getLevel(),
                document.getLanguage(),
                document.getCoverStyle(),
                Boolean.TRUE.equals(document.getFeatured()),
                document.getPublishedAt(),
                downloadCount,
                viewCount,
                institutionId,
                institutionName,
                majorId,
                majorName,
                getFileFormat(document),
                subjectId,
                subjectName,
                tagNames);
    }

    /** Document -> ManagedDocument (thông tin cho trang quản lý). */
    public ManagedDocument toManagedDocument(Document document) {
        Long authorId = null;
        String authorName = "Ban biên tập";
        if (document.getAuthor() != null) {
            authorId = document.getAuthor().getId();
            authorName = document.getAuthor().getUsername();
        }

        return new ManagedDocument(
                toSummary(document),
                document.getDescription(),
                authorId,
                authorName,
                document.getStatus(),
                document.getReviewNote(),
                document.getCreatedAt(),
                document.getUpdatedAt(),
                document.getVersion());
    }

    /** Định dạng của file đầu tiên. VD: "bai-giang.pdf" -> "PDF". Không có file thì trả về "FILE". */
    private String getFileFormat(Document document) {
        List<DocumentFile> files = documentFileRepository.findByDocumentIdAndActiveTrueOrderByIdAsc(document.getId());
        if (files.isEmpty()) {
            return "FILE";
        }
        return TextUtils.fileExtension(files.get(0).getOriginalName());
    }
}
