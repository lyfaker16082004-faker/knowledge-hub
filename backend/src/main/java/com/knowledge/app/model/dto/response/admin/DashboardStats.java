package com.knowledge.app.model.dto.response.admin;

import java.util.List;

/**
 * Số liệu cho biểu đồ trang Tổng quan của admin.
 *
 * @param days       danh sách ngày (yyyy-MM-dd) trong khoảng xem, cũ trước
 * @param users      số tài khoản mới mỗi ngày
 * @param documents  số tài liệu mới mỗi ngày
 * @param posts      số bài viết cộng đồng mới mỗi ngày
 * @param downloads  số lượt tải mỗi ngày
 * @param views      số lượt xem tài liệu mỗi ngày
 * @param revenue    doanh thu Pro (VNPAY đã thanh toán) 6 tháng gần nhất
 * @param categories số tài liệu theo chủ đề
 * @param institutions trường có nhiều thành viên nhất
 * @param viewSources lượt xem theo nguồn vào trang (related, search, library...) trong khoảng xem
 */
public record DashboardStats(List<String> days, List<Long> users, List<Long> documents, List<Long> posts,
        List<Long> downloads, List<Long> views, List<Point> revenue, List<Point> categories,
        List<Point> institutions, List<Point> viewSources) {

    /** Một cột / một thanh: nhãn và giá trị. */
    public record Point(String label, long value) {
    }
}
