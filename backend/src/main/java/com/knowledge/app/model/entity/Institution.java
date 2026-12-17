package com.knowledge.app.model.entity;

import com.knowledge.app.model.entity.base.ProposableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Trường / tổ chức (bảng "institutions").
 */
@Entity
@Table(name = "institutions")
public class Institution extends ProposableEntity {

    @Column(nullable = false, length = 255, unique = true)
    private String name;

    @Column(nullable = false, length = 20)
    private String type; // UNIVERSITY, COMPANY hoặc OTHER

    /** Mã trường (VD: mã tuyển sinh BKA). Duy nhất, có thể trống với tổ chức tự thêm. */
    @Column(length = 20, unique = true)
    private String code;

    /** Tên viết tắt / tên gọi khác, cách nhau dấu phẩy (VD: "HUST, ĐHBK Hà Nội"). Dùng khi tìm kiếm. */
    @Column(name = "short_name", length = 255)
    private String shortName;

    /** Tỉnh / thành phố, giúp phân biệt các trường trùng tên. */
    @Column(length = 100)
    private String province;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getShortName() {
        return shortName;
    }

    public void setShortName(String shortName) {
        this.shortName = shortName;
    }

    public String getProvince() {
        return province;
    }

    public void setProvince(String province) {
        this.province = province;
    }
}
