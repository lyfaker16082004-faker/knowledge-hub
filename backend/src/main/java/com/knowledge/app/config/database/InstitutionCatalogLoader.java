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

import com.knowledge.app.model.entity.Institution;
import com.knowledge.app.model.enums.InstitutionType;
import com.knowledge.app.repository.InstitutionRepository;

/**
 * Đưa danh sách trường từ file CSV vào database mỗi lần backend khởi động.
 * File: src/main/resources/data/institutions.csv
 */
@Component
@Order(2)
public class InstitutionCatalogLoader implements ApplicationRunner {

    private final InstitutionRepository institutionRepository;

    public InstitutionCatalogLoader(InstitutionRepository institutionRepository) {
        this.institutionRepository = institutionRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        ClassPathResource file = new ClassPathResource("data/institutions.csv");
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

                // Tách dòng thành 4 cột
                String[] cols = line.split(";", -1);
                if (cols.length < 4) {
                    continue; // Dòng thiếu cột thì bỏ qua
                }
                String code = cols[0].strip().toUpperCase();
                String name = cols[1].strip();
                String shortName = cols[2].strip();
                String province = cols[3].strip();

                saveInstitution(code, name, shortName, province);
            }
        }
    }

    /** Lưu một trường vào database (nếu chưa có). */
    private void saveInstitution(String code, String name, String shortName, String province) {
        // 1. Đã có trường mang mã này -> bỏ qua (không ghi đè chỗ admin đã sửa)
        if (institutionRepository.existsByCodeIgnoreCase(code)) {
            return;
        }

        // 2. Đã có trường cùng tên nhưng chưa có mã (dữ liệu mẫu cũ) -> bổ sung thông tin
        Institution institution = institutionRepository.findFirstByNameIgnoreCase(name).orElse(null);
        if (institution != null) {
            if (institution.getCode() == null) {
                institution.setCode(code);
                institution.setShortName(shortName);
                institution.setProvince(province);
                institutionRepository.save(institution);
            }
            return;
        }

        // 3. Chưa có -> thêm trường mới
        institution = new Institution();
        institution.setCode(code);
        institution.setName(name);
        institution.setShortName(shortName);
        institution.setProvince(province);
        institution.setType(InstitutionType.UNIVERSITY.name());
        institutionRepository.save(institution);
    }
}
