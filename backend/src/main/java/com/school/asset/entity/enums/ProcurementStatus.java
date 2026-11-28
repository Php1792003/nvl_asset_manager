// backend/src/main/java/com/school/asset/entity/enums/ProcurementStatus.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ProcurementStatus {
    PENDING("Chờ duyệt", "warning"),
    APPROVED("Đã duyệt", "success"),
    REJECTED("Từ chối", "danger");

    private final String label;
    private final String badgeClass;
}
