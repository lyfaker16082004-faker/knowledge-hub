package com.knowledge.app.common.util;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Các hàm xử lý chuỗi dùng chung.
 */
public final class TextUtils {

    private TextUtils() {
        // Class tiện ích, chỉ có hàm static
    }

    /**
     * Thoát các ký tự đặc biệt của LIKE trong SQL (% và _) để tìm đúng ký tự đó.
     * Dùng "!" làm ký tự thoát, nên câu SQL phải có ESCAPE '!'.
     * VD: "50%" -> "50!%".
     */
    public static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    // ----- Tìm kiếm theo từng từ -----
    // Database dùng collation utf8mb4_unicode_ci nên LIKE đã bỏ qua hoa/thường và dấu ("lap" khớp "Lập"),
    // riêng "đ" vẫn khác "d" -> cột và từ khóa đều đổi "đ" thành "d" trước khi so.

    /** Biểu thức SQL của một cột đã chuẩn hóa để tìm: chữ thường, "đ" -> "d". */
    public static String foldSql(String column) {
        return "REPLACE(LOWER(" + column + "), 'đ', 'd')";
    }

    /**
     * Tách từ khóa thành các từ để tìm: bỏ khoảng trắng thừa, bỏ dấu # ở đầu, chữ thường, "đ" -> "d".
     * Tối đa 8 từ. VD: "  Lập trình  #Java " -> [lập, trình, java]
     */
    public static List<String> searchWords(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        return Arrays.stream(keyword.trim().toLowerCase(Locale.ROOT).replace('đ', 'd').split("[\\s,;]+"))
                .map(word -> word.replaceFirst("^#+", ""))
                .filter(word -> !word.isEmpty())
                .limit(8)
                .toList();
    }

    /**
     * Điều kiện SQL "mọi từ đều có mặt" (không cần liền nhau, không theo thứ tự).
     * Mỗi từ phải khớp ít nhất một trong các cột. Một phần tử của columns có chứa "?" được coi là
     * điều kiện viết sẵn (VD: EXISTS ... LIKE ?) và tự chuẩn hóa cột bên trong.
     * Tham số được thêm vào params theo đúng thứ tự dấu "?". Không có từ nào thì trả về "1 = 1".
     *
     * VD: wordsCondition("lap trinh", params, "d.title") ->
     * (REPLACE(LOWER(d.title), 'đ', 'd') LIKE ? ESCAPE '!') AND (REPLACE(...) LIKE ? ESCAPE '!')
     */
    public static String wordsCondition(String keyword, List<Object> params, String... columns) {
        // Dấu phẩy / chấm phẩy tách các cụm thay thế nhau: "an ninh mạng, bảo mật" = cụm 1 HOẶC cụm 2.
        // Cụm trùng nhau chỉ tính một lần; tối đa 5 cụm.
        List<String> groups = Arrays.stream((keyword == null ? "" : keyword).split("[,;]"))
                .map(group -> String.join(" ", searchWords(group)))
                .filter(group -> !group.isEmpty())
                .distinct()
                .limit(5)
                .toList();
        if (groups.isEmpty()) {
            return "1 = 1";
        }
        if (groups.size() == 1) {
            return groupCondition(groups.get(0), params, columns);
        }
        StringBuilder sql = new StringBuilder();
        for (String group : groups) {
            if (!sql.isEmpty()) {
                sql.append(" OR ");
            }
            sql.append("(").append(groupCondition(group, params, columns)).append(")");
        }
        return sql.toString();
    }

    /**
     * Điều kiện "cột chứa nguyên cụm liền nhau" (một trong các cụm tách bằng dấu phẩy), dùng để xếp hạng.
     * VD: phraseCondition("mạng máy tính", params, "d.title") -> REPLACE(LOWER(d.title), 'đ', 'd') LIKE '%mạng máy tính%'
     */
    public static String phraseCondition(String keyword, List<Object> params, String column) {
        List<String> groups = Arrays.stream((keyword == null ? "" : keyword).split("[,;]"))
                .map(group -> String.join(" ", searchWords(group)))
                .filter(group -> !group.isEmpty())
                .distinct()
                .limit(5)
                .toList();
        if (groups.isEmpty()) {
            return "1 = 0";
        }
        StringBuilder sql = new StringBuilder();
        for (String group : groups) {
            if (!sql.isEmpty()) {
                sql.append(" OR ");
            }
            sql.append(foldSql(column)).append(" LIKE ? ESCAPE '!'");
            params.add("%" + escapeLike(group) + "%");
        }
        return "(" + sql + ")";
    }

    /** Điều kiện cho một cụm: mọi từ trong cụm đều phải khớp ít nhất một cột. */
    private static String groupCondition(String group, List<Object> params, String... columns) {
        List<String> words = searchWords(group);
        StringBuilder sql = new StringBuilder();
        for (String word : words) {
            String pattern = "%" + escapeLike(word) + "%";
            if (!sql.isEmpty()) {
                sql.append(" AND ");
            }
            sql.append("(");
            for (int i = 0; i < columns.length; i++) {
                if (i > 0) {
                    sql.append(" OR ");
                }
                sql.append(columns[i].contains("?") ? columns[i] : foldSql(columns[i]) + " LIKE ? ESCAPE '!'");
                params.add(pattern);
            }
            sql.append(")");
        }
        return sql.toString();
    }

    /** Mẫu LIKE cho truy vấn JPQL: các từ nối bằng %, VD "nguyen an" -> "%nguyen%an%". */
    public static String wordsPattern(String keyword) {
        List<String> words = searchWords(keyword);
        return words.isEmpty() ? "%" : "%" + String.join("%", words.stream().map(TextUtils::escapeLike).toList()) + "%";
    }

    /**
     * Chuyển chuỗi tiếng Việt thành slug không dấu, tối đa 180 ký tự.
     * VD: "Học Java cơ bản" -> "hoc-java-co-ban"
     */
    public static String toSlug(String text) {
        // Bước 1: Bỏ dấu tiếng Việt (đ -> d, các dấu thanh bị tách ra rồi xoá đi)
        String noAccent = text.replace('đ', 'd').replace('Đ', 'D');
        noAccent = Normalizer.normalize(noAccent, Normalizer.Form.NFKD).replaceAll("\\p{M}", "");

        // Bước 2: Chữ thường, thay ký tự đặc biệt bằng "-", bỏ "-" ở đầu và cuối
        String slug = noAccent.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");

        // Bước 3: Giới hạn độ dài
        if (slug.length() > 180) {
            slug = slug.substring(0, 180);
        }
        return slug;
    }

    /**
     * Chữ cái đầu của mỗi từ (không dấu), để tìm theo tên viết tắt.
     * VD: "Công nghệ thông tin" -> "cntt", "Tài chính – Ngân hàng" -> "tcnh".
     */
    public static String initials(String text) {
        StringBuilder result = new StringBuilder();
        for (String word : toSlug(text).split("-")) {
            if (!word.isEmpty()) {
                result.append(word.charAt(0));
            }
        }
        return result.toString();
    }

    /**
     * Lấy đuôi file viết hoa. VD: "bai-giang.pdf" -> "PDF".
     */
    public static String fileExtension(String fileName) {
        return fileName.substring(fileName.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT);
    }
}
