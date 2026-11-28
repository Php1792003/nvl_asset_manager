// backend/src/main/java/com/school/asset/entity/enums/LoanStatus.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum LoanStatus {
    ACTIVE("Đang mượn", "primary"),
    RETURNED("Đã trả", "success"),
    OVERDUE("Quá hạn", "danger");

    private final String label;
    private final String badgeClass;
}
