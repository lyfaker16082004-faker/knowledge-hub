package com.knowledge.app.service.impl.document;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.model.enums.DocumentStatus;
import com.knowledge.app.model.enums.UserStatus;
import com.knowledge.app.common.response.PageResponse;
import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.model.dto.response.document.DocumentSummary;
import com.knowledge.app.model.entity.Document;
import com.knowledge.app.model.entity.DocumentView;
import com.knowledge.app.model.entity.User;
import com.knowledge.app.model.mapper.DocumentMapper;
import com.knowledge.app.repository.DocumentRepository;
import com.knowledge.app.repository.DocumentViewRepository;
import com.knowledge.app.repository.UserRepository;
import com.knowledge.app.service.document.DocumentViewService;

@Service
@Transactional(readOnly = true)
public class DocumentViewServiceImpl implements DocumentViewService {

    /** Cùng một người xem lại cùng tài liệu trong khoảng này chỉ tính 1 lượt (tránh F5 liên tục). */
    private static final int DEDUPE_MINUTES = 30;

    /** Các nguồn vào trang hợp lệ. Giá trị khác được ghi là "direct". */
    private static final Set<String> SOURCES = Set.of(
            "direct", "home", "library", "search", "related", "recommend", "bookmarks", "history", "profile", "manage");

    private final DocumentViewRepository viewRepository;
    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;
    private final DocumentMapper documentMapper;

    public DocumentViewServiceImpl(DocumentViewRepository viewRepository, DocumentRepository documentRepository,
            UserRepository userRepository, DocumentMapper documentMapper) {
        this.viewRepository = viewRepository;
        this.documentRepository = documentRepository;
        this.userRepository = userRepository;
        this.documentMapper = documentMapper;
    }

    @Override
    @Transactional
    public boolean record(Long documentId, Long userId, String source, String visitor) {
        // Bước 1: chỉ tính lượt xem của tài liệu đã công bố
        Optional<Document> found = documentRepository.findByIdAndStatus(documentId, DocumentStatus.PUBLISHED.name());
        if (found.isEmpty()) {
            return false;
        }
        Document document = found.get();

        // Bước 2: xác định người xem (đã đăng nhập hoặc khách)
        User viewer = null;
        String visitorHash = null;
        if (userId != null) {
            viewer = userRepository.findById(userId)
                    .filter(user -> UserStatus.ACTIVE.is(user.getStatus()))
                    .orElse(null);
            if (viewer == null) {
                return false;
            }
            // Tác giả xem tài liệu của chính mình thì không tính
            if (document.getAuthor() != null && document.getAuthor().getId().equals(userId)) {
                return false;
            }
        } else {
            if (visitor == null || visitor.isBlank()) {
                return false; // khách không gửi mã trình duyệt thì không chống trùng được -> bỏ qua
            }
            visitorHash = sha256("visitor:" + visitor);
        }

        // Bước 3: chống đếm trùng trong 30 phút
        LocalDateTime now = TimeUtils.now();
        LocalDateTime since = now.minusMinutes(DEDUPE_MINUTES);
        boolean seenRecently = viewer != null
                ? viewRepository.existsByDocumentIdAndViewerIdAndViewedAtAfter(documentId, userId, since)
                : viewRepository.existsByDocumentIdAndVisitorHashAndViewedAtAfter(documentId, visitorHash, since);
        if (seenRecently) {
            return false;
        }

        // Bước 4: lưu
        DocumentView view = new DocumentView();
        view.setDocument(document);
        view.setViewer(viewer);
        view.setVisitorHash(visitorHash);
        view.setSource(normalizeSource(source));
        view.setViewedAt(now);
        viewRepository.save(view);
        return true;
    }

    @Override
    public PageResponse<DocumentSummary> recent(Long userId, int page, int size) {
        Page<Object[]> result = viewRepository.recentByViewer(userId, PageRequest.of(page, size));

        // Lấy các tài liệu một lần rồi sắp lại đúng thứ tự xem gần nhất
        List<Long> ids = new ArrayList<>();
        for (Object[] row : result.getContent()) {
            ids.add((Long) row[0]);
        }
        Map<Long, Document> byId = documentRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Document::getId, Function.identity()));

        List<DocumentSummary> items = new ArrayList<>();
        for (Long id : ids) {
            Document document = byId.get(id);
            if (document != null) {
                items.add(documentMapper.toSummary(document));
            }
        }
        return new PageResponse<>(items, result.getTotalElements(), result.getTotalPages(), page, size);
    }

    private static String normalizeSource(String source) {
        if (source == null) {
            return "direct";
        }
        String value = source.trim().toLowerCase();
        return SOURCES.contains(value) ? value : "direct";
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 không khả dụng", e);
        }
    }
}
