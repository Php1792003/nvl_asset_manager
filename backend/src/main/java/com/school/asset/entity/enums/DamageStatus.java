// backend/src/main/java/com/school/asset/entity/enums/DamageStatus.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum DamageStatus {
    OPEN("Mới báo", "danger"),
    IN_PROGRESS("Đang xử lý", "warning"),
    RESOLVED("Đã xử lý", "success");

    private final String label;
    private final String badgeClass;
}
