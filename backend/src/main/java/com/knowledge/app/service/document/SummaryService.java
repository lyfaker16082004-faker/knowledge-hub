package com.knowledge.app.service.document;

import com.knowledge.app.model.dto.response.document.SummaryResult;

/**
 * "Tóm tắt ý chính" - chỉ tài khoản Pro (và admin).
 *
 * Người dùng bấm nút thì mới tóm tắt: backend gửi file của tài liệu sang dịch vụ Python
 * (ai/summarizer/summarizer_service.py), chờ kết quả rồi trả về luôn. Không lưu database,
 * nên người đăng sửa / thay file thì lần bấm sau ra bản tóm tắt theo file mới.
 */
public interface SummaryService {

    SummaryResult summarize(Long documentId, Long viewerId);
}
