package com.knowledge.app.service.impl.document;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.exception.ApiException;
import com.knowledge.app.common.util.TimeUtils;
import com.knowledge.app.model.dto.response.document.Interests;
import com.knowledge.app.model.dto.response.document.Recommendations;
import com.knowledge.app.model.entity.Category;
import com.knowledge.app.model.entity.Document;
import com.knowledge.app.model.entity.UserInterest;
import com.knowledge.app.model.mapper.DocumentMapper;
import com.knowledge.app.repository.CategoryRepository;
import com.knowledge.app.repository.DocumentRepository;
import com.knowledge.app.repository.UserInterestRepository;
import com.knowledge.app.repository.UserRepository;
import com.knowledge.app.service.document.RecommendationService;

/**
 * "Gợi ý cho bạn" theo nội dung (content-based filtering), cách làm đã chọn ở phần nghiên cứu recommender-lab (notebook 12–13, để ngoài project).
 *
 * <pre>
 * 1. Lịch sử: tài liệu người dùng đã xem / tải / lưu. Tải, lưu nặng hơn xem; tương tác càng cũ trọng số càng nhỏ.
 * 2. Hồ sơ sở thích = trung bình có trọng số vector TF-IDF của các tài liệu đó.
 * 3. Điểm của mỗi tài liệu = cosine(hồ sơ, vector tài liệu). Bỏ tài liệu đã tương tác, tài liệu của chính mình,
 *    tài liệu gần như trùng với tài liệu đã xem hoặc với gợi ý đứng trước.
 * 4. Lý do: "Vì bạn đã xem X" - X là tài liệu trong lịch sử giống gợi ý nhất.
 * 5. Chưa có lịch sử: tài liệu phổ biến trong các chủ đề người dùng chọn là quan tâm (xen kẽ từng chủ đề),
 *    rồi cùng ngành, rồi phổ biến chung (tối đa 2 tài liệu / môn).
 *    Mới xem 1-2 tài liệu: trộn phần theo sở thích với phần phổ biến.
 * </pre>
 *
 * Vector do Python ghi vào bảng document_vectors; ở đây giữ trong bộ nhớ và nạp lại khi bảng có bản mới.
 */
@Service
@Transactional(readOnly = true)
public class RecommendationServiceImpl implements RecommendationService {

    private static final Logger log = LoggerFactory.getLogger(RecommendationServiceImpl.class);

    /** Gợi ý giống một tài liệu đã xem từ mức này trở lên coi như bản trùng, không gợi ý. */
    private static final double NEAR_DUPLICATE = 0.9;

    /** Lịch sử ít hơn số tài liệu này thì chỉ một phần danh sách là theo sở thích. */
    private static final int ENOUGH_HISTORY = 3;

    /** Tối đa bao nhiêu tài liệu cùng môn trong danh sách phổ biến. */
    private static final int POPULAR_PER_SUBJECT = 2;

    private final JdbcTemplate jdbc;
    private final DocumentRepository documentRepository;
    private final DocumentMapper documentMapper;
    private final UserInterestRepository interestRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;

    private final double viewWeight;
    private final double downloadWeight;
    private final double bookmarkWeight;
    private final double halfLifeDays;
    private final double popularityShare;
    private final int historyLimit;
    private final long reloadMillis;

    /** Bộ vector đang dùng. Thay cả bộ một lần khi có bản mới (không sửa từng phần tử). */
    private volatile VectorSet vectors = new VectorSet(null, Map.of());
    private volatile long checkedAt;

    public RecommendationServiceImpl(JdbcTemplate jdbc, DocumentRepository documentRepository,
            DocumentMapper documentMapper, UserInterestRepository interestRepository,
            CategoryRepository categoryRepository, UserRepository userRepository,
            @Value("${app.recommend.weight.view:1}") double viewWeight,
            @Value("${app.recommend.weight.download:3}") double downloadWeight,
            @Value("${app.recommend.weight.bookmark:3}") double bookmarkWeight,
            @Value("${app.recommend.half-life-days:30}") double halfLifeDays,
            @Value("${app.recommend.popularity-share:0}") double popularityShare,
            @Value("${app.recommend.history-limit:50}") int historyLimit,
            @Value("${app.recommend.reload-seconds:300}") long reloadSeconds) {
        this.jdbc = jdbc;
        this.documentRepository = documentRepository;
        this.documentMapper = documentMapper;
        this.interestRepository = interestRepository;
        this.categoryRepository = categoryRepository;
        this.userRepository = userRepository;
        this.viewWeight = viewWeight;
        this.downloadWeight = downloadWeight;
        this.bookmarkWeight = bookmarkWeight;
        this.halfLifeDays = halfLifeDays;
        this.popularityShare = popularityShare;
        this.historyLimit = historyLimit;
        this.reloadMillis = reloadSeconds * 1000;
    }

    // =========================================================
    // PHẦN 1: GỢI Ý
    // =========================================================

    @Override
    public Recommendations forUser(Long userId, int size) {
        VectorSet set = currentVectors();
        Map<Long, Candidate> visible = visibleDocuments(userId);
        Map<Long, Double> history = history(userId);

        // Tài liệu dùng để tính sở thích: còn hiển thị, có vector, không phải của chính mình, gần nhất trước
        List<Long> profileDocs = new ArrayList<>();
        for (Long id : history.keySet()) {
            Candidate doc = visible.get(id);
            if (doc != null && !doc.own() && set.vectors().containsKey(id)) {
                profileDocs.add(id);
                if (profileDocs.size() == historyLimit) {
                    break;
                }
            }
        }

        List<Draft> drafts = new ArrayList<>();
        Set<Long> chosen = new HashSet<>();
        if (!profileDocs.isEmpty()) {
            int personalSlots = profileDocs.size() >= ENOUGH_HISTORY ? size : (int) Math.ceil(size * 0.6);
            for (Pick pick : personal(set, visible, history, profileDocs, personalSlots)) {
                drafts.add(new Draft(pick.id(), "Vì bạn đã xem: " + pick.becauseOfTitle(), pick.becauseOfId(),
                        pick.becauseOfTitle(), pick.score()));
                chosen.add(pick.id());
            }
        }
        int personalCount = drafts.size();

        // Phần còn lại: phổ biến (ưu tiên chủ đề quan tâm, rồi cùng ngành)
        Long majorId = userMajor(userId);
        List<Long> interests = interestRepository.categoryIds(userId);
        boolean interestUsed = false;
        boolean majorUsed = false;
        if (drafts.size() < size) {
            for (Candidate doc : popular(visible, history.keySet(), chosen, majorId, interests,
                    size - drafts.size())) {
                String reason;
                if (interests.contains(doc.categoryId())) {
                    interestUsed = true;
                    reason = "Vì bạn quan tâm: " + doc.categoryName();
                } else if (majorId != null && majorId.equals(doc.majorId())) {
                    majorUsed = true;
                    reason = "Phổ biến trong ngành của bạn";
                } else {
                    reason = "Phổ biến trên Knowledge Hub";
                }
                drafts.add(new Draft(doc.id(), reason, null, null, doc.popularity()));
                chosen.add(doc.id());
            }
        }

        String mode = personalCount > 0 && personalCount == drafts.size() ? "personal"
                : personalCount > 0 ? "mixed" : interestUsed ? "interest" : majorUsed ? "major" : "popular";
        return new Recommendations(mode, attachDocuments(drafts));
    }

    /** Đọc các tài liệu một lần rồi tạo thẻ theo đúng thứ tự gợi ý. */
    private List<Recommendations.Item> attachDocuments(List<Draft> drafts) {
        Map<Long, Document> byId = documentRepository.findAllById(drafts.stream().map(Draft::id).toList()).stream()
                .collect(Collectors.toMap(Document::getId, Function.identity()));
        List<Recommendations.Item> items = new ArrayList<>();
        for (Draft draft : drafts) {
            Document document = byId.get(draft.id());
            if (document != null) {
                items.add(new Recommendations.Item(documentMapper.toSummary(document), draft.reason(),
                        draft.becauseOfId(), draft.becauseOfTitle(), round(draft.score())));
            }
        }
        return items;
    }

    /** Gợi ý theo sở thích: cosine giữa hồ sơ và từng tài liệu. */
    private List<Pick> personal(VectorSet set, Map<Long, Candidate> visible, Map<Long, Double> history,
            List<Long> profileDocs, int limit) {
        // Hồ sơ = tổng có trọng số các vector (mảng dày, độ dài = kích thước từ điển)
        double[] profile = new double[set.dimension()];
        for (Long id : profileDocs) {
            set.vectors().get(id).addTo(profile, history.get(id));
        }
        double norm = Math.sqrt(dot(profile, profile));
        if (norm == 0) {
            return List.of();
        }

        List<Pick> scored = new ArrayList<>();
        for (Candidate doc : visible.values()) {
            SparseVector vector = set.vectors().get(doc.id());
            if (vector == null || doc.own() || history.containsKey(doc.id())) {
                continue;
            }
            double cosine = vector.dot(profile) / norm;
            if (cosine <= 0) {
                continue; // Không có từ nào chung với sở thích
            }
            double score = (1 - popularityShare) * cosine + popularityShare * doc.popularity();
            scored.add(new Pick(doc.id(), score, null, null));
        }
        scored.sort(Comparator.comparingDouble(Pick::score).reversed().thenComparing(Pick::id));

        // Lấy lần lượt từ trên xuống; mỗi gợi ý tìm tài liệu đã xem giống nó nhất để làm lý do
        List<Pick> picks = new ArrayList<>();
        for (Pick pick : scored) {
            SparseVector vector = set.vectors().get(pick.id());
            Long bestId = null;
            double best = -1;
            for (Long seenId : profileDocs) {
                double similarity = vector.dot(set.vectors().get(seenId));
                if (similarity > best) {
                    best = similarity;
                    bestId = seenId;
                }
            }
            if (best >= NEAR_DUPLICATE) {
                continue; // Gần như trùng tài liệu đã xem (đăng lại, bản sao)
            }
            boolean copyOfPicked = false;
            for (Pick picked : picks) {
                if (vector.dot(set.vectors().get(picked.id())) >= NEAR_DUPLICATE) {
                    copyOfPicked = true; // Gần như trùng một gợi ý đã chọn -> chỉ giữ một bản
                    break;
                }
            }
            if (copyOfPicked) {
                continue;
            }
            picks.add(new Pick(pick.id(), pick.score(), bestId, visible.get(bestId).title()));
            if (picks.size() == limit) {
                break;
            }
        }
        return picks;
    }

    /**
     * Tài liệu phổ biến chưa xem, theo thứ tự: chủ đề quan tâm (lần lượt mỗi chủ đề một tài liệu để chủ đề nào
     * cũng có mặt), cùng ngành, còn lại. Tối đa 2 tài liệu / môn (thiếu thì bỏ giới hạn môn).
     */
    private List<Candidate> popular(Map<Long, Candidate> visible, Set<Long> seen, Set<Long> chosen, Long majorId,
            List<Long> interests, int limit) {
        List<Candidate> byPopularity = visible.values().stream()
                .filter(doc -> !doc.own() && !seen.contains(doc.id()) && !chosen.contains(doc.id()))
                .sorted(Comparator.comparingDouble(Candidate::popularity).reversed()
                        .thenComparing(Comparator.comparingLong(Candidate::id).reversed()))
                .toList();

        // 1. Chủ đề quan tâm: mỗi chủ đề một hàng đợi, lấy xen kẽ
        List<Candidate> pool = new ArrayList<>();
        List<Deque<Candidate>> queues = new ArrayList<>();
        for (Long categoryId : interests) {
            queues.add(new ArrayDeque<>(byPopularity.stream()
                    .filter(doc -> categoryId.equals(doc.categoryId())).toList()));
        }
        boolean added = true;
        while (added) {
            added = false;
            for (Deque<Candidate> queue : queues) {
                if (!queue.isEmpty()) {
                    pool.add(queue.poll());
                    added = true;
                }
            }
        }
        // 2. Cùng ngành, 3. còn lại (mỗi nhóm vẫn theo độ phổ biến)
        for (Candidate doc : byPopularity) {
            if (!interests.contains(doc.categoryId()) && majorId != null && majorId.equals(doc.majorId())) {
                pool.add(doc);
            }
        }
        for (Candidate doc : byPopularity) {
            if (!interests.contains(doc.categoryId()) && !(majorId != null && majorId.equals(doc.majorId()))) {
                pool.add(doc);
            }
        }

        List<Candidate> result = new ArrayList<>();
        Map<Long, Integer> perSubject = new HashMap<>();
        for (Candidate doc : pool) {
            if (result.size() == limit) {
                return result;
            }
            if (doc.subjectId() != null && perSubject.getOrDefault(doc.subjectId(), 0) >= POPULAR_PER_SUBJECT) {
                continue;
            }
            result.add(doc);
            if (doc.subjectId() != null) {
                perSubject.merge(doc.subjectId(), 1, Integer::sum);
            }
        }
        for (Candidate doc : pool) { // Chưa đủ: bỏ giới hạn môn
            if (result.size() == limit) {
                break;
            }
            if (!result.contains(doc)) {
                result.add(doc);
            }
        }
        return result;
    }

    // =========================================================
    // PHẦN 1b: CHỦ ĐỀ QUAN TÂM
    // =========================================================

    @Override
    public Interests interests(Long userId) {
        return new Interests(interestRepository.categoryIds(userId), !history(userId).isEmpty());
    }

    @Override
    @Transactional
    public Interests saveInterests(Long userId, List<Long> categoryIds) {
        Set<Long> wanted = new LinkedHashSet<>(categoryIds); // bỏ trùng, giữ thứ tự chọn
        Map<Long, Category> active = new HashMap<>();
        for (Category category : categoryRepository.findByActiveTrueOrderBySortOrderAscNameAsc()) {
            active.put(category.getId(), category);
        }
        for (Long id : wanted) {
            if (!active.containsKey(id)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Chủ đề không tồn tại hoặc đã ẩn");
            }
        }

        interestRepository.removeForUser(userId);
        for (Long id : wanted) {
            UserInterest interest = new UserInterest();
            interest.setUser(userRepository.getReferenceById(userId));
            interest.setCategory(active.get(id));
            interestRepository.save(interest);
        }
        return interests(userId);
    }

    // =========================================================
    // PHẦN 2: ĐỌC DỮ LIỆU
    // =========================================================

    /** Tài liệu đang hiện trên thư viện kèm độ phổ biến (0-1, theo log số lượt xem / tải / lưu của thành viên). */
    private Map<Long, Candidate> visibleDocuments(Long userId) {
        String sql = "SELECT d.id, d.title, d.author_id, d.subject_id, d.major_id, c.id AS category_id, c.name AS category_name,"
                + " (SELECT COUNT(*) FROM document_views v WHERE v.document_id = d.id AND v.viewer_id IS NOT NULL)"
                + " + (SELECT COUNT(*) FROM document_downloads dl WHERE dl.document_id = d.id)"
                + " + (SELECT COUNT(*) FROM document_bookmarks b WHERE b.document_id = d.id) AS interactions"
                + " FROM documents d JOIN categories c ON c.id = d.category_id AND c.active = true"
                + " WHERE d.status = 'PUBLISHED'";
        List<Candidate> rows = jdbc.query(sql, (row, n) -> new Candidate(
                row.getLong("id"),
                row.getString("title"),
                userId.equals(row.getObject("author_id", Long.class)),
                row.getObject("subject_id", Long.class),
                row.getObject("major_id", Long.class),
                row.getLong("category_id"),
                row.getString("category_name"),
                Math.log1p(row.getLong("interactions"))));

        double max = rows.stream().mapToDouble(Candidate::popularity).max().orElse(0);
        Map<Long, Candidate> result = new LinkedHashMap<>();
        for (Candidate doc : rows) {
            double popularity = max > 0 ? doc.popularity() / max : 0;
            result.put(doc.id(), new Candidate(doc.id(), doc.title(), doc.own(), doc.subjectId(), doc.majorId(),
                    doc.categoryId(), doc.categoryName(), popularity));
        }
        return result;
    }

    /**
     * Lịch sử của người dùng: mã tài liệu -> trọng số (cộng dồn mọi lần xem / tải / lưu, giảm theo thời gian).
     * Thứ tự: tài liệu tương tác gần nhất trước.
     */
    private Map<Long, Double> history(Long userId) {
        String sql = "SELECT document_id, kind, at FROM ("
                + " SELECT document_id, 'view' AS kind, viewed_at AS at FROM document_views WHERE viewer_id = ?"
                + " UNION ALL SELECT document_id, 'download', created_at FROM document_downloads WHERE user_id = ?"
                + " UNION ALL SELECT document_id, 'bookmark', created_at FROM document_bookmarks WHERE user_id = ?"
                + ") h ORDER BY at DESC";
        LocalDateTime now = TimeUtils.now();
        Map<Long, Double> weights = new LinkedHashMap<>();
        jdbc.query(sql, row -> {
            String kind = row.getString("kind");
            double weight = "view".equals(kind) ? viewWeight : "download".equals(kind) ? downloadWeight : bookmarkWeight;
            Timestamp at = row.getTimestamp("at");
            double days = Math.max(0, Duration.between(at.toLocalDateTime(), now).toHours() / 24.0);
            weights.merge(row.getLong("document_id"), weight * Math.pow(0.5, days / halfLifeDays), Double::sum);
        }, userId, userId, userId);
        return weights;
    }

    private Long userMajor(Long userId) {
        List<Long> rows = jdbc.query("SELECT major_id FROM users WHERE id = ?",
                (row, n) -> row.getObject("major_id", Long.class), userId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    // =========================================================
    // PHẦN 3: VECTOR TRONG BỘ NHỚ
    // =========================================================

    /** Bộ vector hiện tại; mỗi reload-seconds kiểm tra built_at một lần, khác thì nạp lại cả bộ. */
    private VectorSet currentVectors() {
        long now = System.currentTimeMillis();
        if (now - checkedAt < reloadMillis) {
            return vectors;
        }
        synchronized (this) {
            if (now - checkedAt < reloadMillis) {
                return vectors;
            }
            checkedAt = now;
            try {
                LocalDateTime builtAt = jdbc.queryForObject("SELECT MAX(built_at) FROM document_vectors",
                        LocalDateTime.class);
                if (builtAt != null && !builtAt.equals(vectors.builtAt())) {
                    vectors = load(builtAt);
                    log.info("Đã nạp {} vector tài liệu (built_at {})", vectors.vectors().size(), builtAt);
                }
            } catch (DataAccessException e) {
                // Chưa có bảng / lỗi đọc: giữ bộ cũ (hoặc rỗng -> chỉ gợi ý phổ biến)
                log.warn("Không đọc được document_vectors, gợi ý theo độ phổ biến: {}", e.getMessage());
            }
            return vectors;
        }
    }

    private VectorSet load(LocalDateTime builtAt) {
        Map<Long, SparseVector> map = new HashMap<>();
        jdbc.query("SELECT document_id, vector FROM document_vectors WHERE built_at = ?",
                row -> {
                    map.put(row.getLong(1), SparseVector.parse(row.getString(2)));
                }, Timestamp.valueOf(builtAt));
        return new VectorSet(builtAt, map);
    }

    private static double dot(double[] a, double[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    private static double round(double value) {
        return Math.round(value * 1000) / 1000.0;
    }

    // =========================================================
    // PHẦN 4: KIỂU DỮ LIỆU NỘI BỘ
    // =========================================================

    /** Một tài liệu có thể gợi ý. popularity: 0-1. own: tài liệu do chính người dùng đăng. */
    private record Candidate(long id, String title, boolean own, Long subjectId, Long majorId, Long categoryId,
            String categoryName, double popularity) {
    }

    private record Pick(long id, double score, Long becauseOfId, String becauseOfTitle) {
    }

    private record Draft(long id, String reason, Long becauseOfId, String becauseOfTitle, double score) {
    }

    private record VectorSet(LocalDateTime builtAt, Map<Long, SparseVector> vectors) {
        int dimension() {
            int max = 0;
            for (SparseVector vector : vectors.values()) {
                max = Math.max(max, vector.maxIndex() + 1);
            }
            return max;
        }
    }

    /** Vector thưa: chỉ lưu các từ có trọng số khác 0, chỉ số tăng dần. */
    private record SparseVector(int[] index, float[] weight) {

        static SparseVector parse(String text) {
            String[] parts = text.trim().split(" ");
            int[] index = new int[parts.length];
            float[] weight = new float[parts.length];
            for (int i = 0; i < parts.length; i++) {
                int colon = parts[i].indexOf(':');
                index[i] = Integer.parseInt(parts[i], 0, colon, 10);
                weight[i] = Float.parseFloat(parts[i].substring(colon + 1));
            }
            return new SparseVector(index, weight);
        }

        int maxIndex() {
            return index.length == 0 ? -1 : index[index.length - 1];
        }

        void addTo(double[] dense, double factor) {
            for (int i = 0; i < index.length; i++) {
                dense[index[i]] += factor * weight[i];
            }
        }

        double dot(double[] dense) {
            double sum = 0;
            for (int i = 0; i < index.length; i++) {
                sum += weight[i] * dense[index[i]];
            }
            return sum;
        }

        /** Tích vô hướng 2 vector thưa (= cosine vì cả hai đã có độ dài 1). */
        double dot(SparseVector other) {
            double sum = 0;
            int i = 0;
            int j = 0;
            while (i < index.length && j < other.index.length) {
                if (index[i] == other.index[j]) {
                    sum += weight[i] * other.weight[j];
                    i++;
                    j++;
                } else if (index[i] < other.index[j]) {
                    i++;
                } else {
                    j++;
                }
            }
            return sum;
        }
    }
}
