package com.knowledge.app.model.dto.response.admin;

/**
 * Số liệu hoạt động của một tài khoản, hiện trong hộp thoại "Chi tiết người dùng" của admin.
 *
 * @param documents          tài liệu đã đăng (không tính đã xóa)
 * @param publishedDocuments trong đó đã công bố
 * @param pendingDocuments   trong đó đang chờ duyệt
 * @param downloadsReceived  lượt người khác tải tài liệu của người này
 * @param downloadsMade      lượt người này tải tài liệu
 * @param posts              bài viết cộng đồng
 * @param comments           bình luận
 * @param likesReceived      lượt thích bài viết của người này
 * @param followers          người theo dõi
 * @param following          đang theo dõi
 * @param savedDocuments     tài liệu đã lưu
 * @param savedPosts         bài viết đã lưu
 * @param amountPaid         tổng tiền đã trả cho Pro (đơn đã thanh toán)
 */
public record UserActivity(long documents, long publishedDocuments, long pendingDocuments, long downloadsReceived,
        long downloadsMade, long posts, long comments, long likesReceived, long followers, long following,
        long savedDocuments, long savedPosts, long amountPaid) {
}
