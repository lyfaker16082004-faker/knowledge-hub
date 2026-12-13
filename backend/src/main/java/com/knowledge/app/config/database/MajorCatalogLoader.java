package com.knowledge.app.config.database;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.knowledge.app.common.util.TextUtils;
import com.knowledge.app.model.entity.Major;
import com.knowledge.app.repository.MajorRepository;

/**
 * Đưa danh mục ngành học từ file CSV vào database mỗi lần backend khởi động.
 * File: src/main/resources/data/majors.csv
 * Mỗi dòng: mã;tên ngành;lĩnh vực. VD: 7480201;Công nghệ thông tin;Máy tính và CNTT
 * Ngành nào đã có (cùng mã hoặc cùng tên) thì bỏ qua, nên chạy lại không bị trùng.
 */
@Component
@Order(3)
public class MajorCatalogLoader implements ApplicationRunner {

    private final MajorRepository majorRepository;

    public MajorCatalogLoader(MajorRepository majorRepository) {
        this.majorRepository = majorRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        ClassPathResource file = new ClassPathResource("data/majors.csv");
        if (!file.exists()) {
            return;
        }

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {

            String line;
            while ((line = reader.readLine()) != null) {
                line = line.strip();

                // Bỏ qua dòng trống, dòng ghi chú (#) và dòng tên cột
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("code;")) {
                    continue;
                }

                // Tách dòng thành 3 cột
                String[] cols = line.split(";", -1);
                if (cols.length < 3) {
                    continue;
                }
                String code = cols[0].strip();
                String name = cols[1].strip();
                String field = cols[2].strip();

                // Đã có thì bỏ qua (không ghi đè chỗ admin đã sửa), chỉ bổ sung tên viết tắt nếu còn thiếu
                Major existing = majorRepository.findByCode(code).orElse(null);
                if (existing != null) {
                    if (existing.getInitials() == null) {
                        existing.setInitials(TextUtils.initials(existing.getName()));
                    }
                    continue;
                }
                if (majorRepository.existsByNameIgnoreCase(name)) {
                    continue;
                }

                Major major = new Major();
                major.setCode(code);
                major.setName(name);
                major.setSlug(TextUtils.toSlug(name));
                major.setInitials(TextUtils.initials(name));
                major.setField(field);
                majorRepository.save(major);
            }
        }
    }
}
