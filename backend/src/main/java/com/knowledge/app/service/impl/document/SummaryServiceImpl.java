package com.knowledge.app.service.impl.document;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.config.StoragePaths;
import com.knowledge.app.model.dto.response.document.SummaryResult;
import com.knowledge.app.model.entity.Document;
import com.knowledge.app.model.entity.DocumentFile;
import com.knowledge.app.model.entity.User;
import com.knowledge.app.model.entity.UserRole;
import com.knowledge.app.model.enums.DocumentStatus;
import com.knowledge.app.model.enums.RoleName;
import com.knowledge.app.repository.DocumentFileRepository;
import com.knowledge.app.repository.DocumentRepository;
import com.knowledge.app.repository.UserRepository;
import com.knowledge.app.repository.UserRoleRepository;
import com.knowledge.app.service.document.SummaryService;

/**
 * Tóm tắt tài liệu khi người dùng bấm nút "Tóm tắt ý chính".
 *
 * Luồng: kiểm tra quyền (Pro / admin) -> lấy file đang dùng của tài liệu -> POST sang dịch vụ Python
 * {documentId, storageKey} kèm header X-Summarizer-Key -> trả các câu tóm tắt cho trình duyệt.
 * Dịch vụ Python chỉ nghe 127.0.0.1 và đọc file trong backend/storage/documents.
 */
@Service
public class SummaryServiceImpl implements SummaryService {

    private static final Logger log = LoggerFactory.getLogger(SummaryServiceImpl.class);

    /** Câu trả lời của dịch vụ Python (chỉ lấy các trường cần dùng). */
    record ServiceReply(String status, List<String> overview, List<SummaryResult.Section> sections,
            String reason, String method, Double seconds) {
    }

    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final TransactionTemplate readOnly; // Đọc database xong mới gọi Python (không giữ kết nối khi chờ)
    private final RestClient client;
    private final String configuredKey;
    private final Path keyFile;

    public SummaryServiceImpl(DocumentRepository documentRepository,
            DocumentFileRepository documentFileRepository,
            UserRepository userRepository,
            UserRoleRepository userRoleRepository,
            StoragePaths storagePaths,
            PlatformTransactionManager transactionManager,
            @Value("${app.summarizer.url:http://127.0.0.1:8090}") String url,
            @Value("${app.summarizer.key:}") String configuredKey,
            @Value("${app.summarizer.timeout-seconds:60}") int timeoutSeconds) {
        this.documentRepository = documentRepository;
        this.documentFileRepository = documentFileRepository;
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.configuredKey = configuredKey;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
        this.keyFile = storagePaths.home().resolve("config/summarizer.key");

        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        // Buffering: gửi kèm Content-Length (server Python không đọc kiểu chunked)
        this.client = RestClient.builder().baseUrl(url)
                .requestFactory(new BufferingClientHttpRequestFactory(factory)).build();
    }

    @Override
    public SummaryResult summarize(Long documentId, Long viewerId) {
        // 1-2. Kiểm tra quyền và lấy file (trong một giao dịch đọc ngắn)
        String storageKey = readOnly.execute(status -> findStorageKey(documentId, viewerId));
        if (storageKey == null) {
            return new SummaryResult("SKIPPED", List.of(), List.of(), "tài liệu không có tệp", null, null);
        }

        // 3. Gọi dịch vụ Python và chờ kết quả (ngoài giao dịch)
        ServiceReply reply = callService(documentId, storageKey);
        boolean done = "DONE".equals(reply.status()) && reply.overview() != null && !reply.overview().isEmpty();
        if (!done) {
            return new SummaryResult("SKIPPED", List.of(), List.of(), reply.reason(), reply.method(), reply.seconds());
        }
        return new SummaryResult("DONE", reply.overview(),
                reply.sections() != null ? reply.sections() : List.of(),
                null, reply.method(), reply.seconds());
    }

    /** Kiểm tra quyền xem tóm tắt, trả storage_key của file đang dùng (null nếu tài liệu không có file). */
    private String findStorageKey(Long documentId, Long viewerId) {
        // Chỉ Pro hoặc admin
        User viewer = userRepository.findById(viewerId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại"));
        boolean admin = isAdmin(viewerId);
        if (!admin && !viewer.isPro()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Tóm tắt ý chính dành cho tài khoản Pro");
        }

        // Tài liệu đã công bố (admin tóm tắt được cả tài liệu đang chờ duyệt)
        Document document = documentRepository.findById(documentId)
                .filter(d -> !DocumentStatus.DELETED.is(d.getStatus()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tài liệu"));
        boolean published = DocumentStatus.PUBLISHED.is(document.getStatus())
                && Boolean.TRUE.equals(document.getCategory().getActive());
        if (!published && !admin) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Tài liệu chưa được công bố");
        }

        List<DocumentFile> files = documentFileRepository.findByDocumentIdAndActiveTrueOrderByIdAsc(documentId);
        return files.isEmpty() ? null : files.get(0).getStorageKey();
    }

    private ServiceReply callService(Long documentId, String storageKey) {
        try {
            ServiceReply reply = client.post().uri("/summarize")
                    .header("X-Summarizer-Key", serviceKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("documentId", documentId, "storageKey", storageKey))
                    .retrieve()
                    .body(ServiceReply.class);
            if (reply == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Dịch vụ tóm tắt trả về rỗng");
            }
            return reply;
        } catch (ResourceAccessException e) {
            // Không kết nối được hoặc quá thời gian chờ
            log.warn("Summarizer unreachable for document {}: {}", documentId, e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Dịch vụ tóm tắt chưa chạy hoặc đang bận, thử lại sau");
        } catch (RestClientResponseException e) {
            log.warn("Summarizer returned {} for document {}", e.getStatusCode().value(), documentId);
            if (e.getStatusCode().value() == 404) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tệp của tài liệu");
            }
            if (e.getStatusCode().value() == 413) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "Tệp quá lớn để tóm tắt");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Dịch vụ tóm tắt bị lỗi, thử lại sau");
        } catch (RestClientException e) {
            log.warn("Summarizer call failed for document {}: {}", documentId, e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Dịch vụ tóm tắt bị lỗi, thử lại sau");
        }
    }

    /** Khóa dùng chung với dịch vụ Python: biến SUMMARIZER_KEY, nếu không có thì đọc backend/config/summarizer.key. */
    private String serviceKey() {
        if (configuredKey != null && !configuredKey.isBlank()) {
            return configuredKey.trim();
        }
        try {
            return Files.readString(keyFile, StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            // File khóa do dịch vụ Python tạo ở lần chạy đầu
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Dịch vụ tóm tắt chưa được cài đặt (chưa có khóa)");
        }
    }

    private boolean isAdmin(Long userId) {
        for (UserRole userRole : userRoleRepository.findWithRoles(userId)) {
            if (RoleName.ADMIN.is(userRole.getRole().getName())) {
                return true;
            }
        }
        return false;
    }
}
