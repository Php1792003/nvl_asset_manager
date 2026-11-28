// backend/src/main/java/com/school/asset/entity/enums/ExtensionStatus.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ExtensionStatus {
    PENDING("Chờ duyệt", "warning"),
    APPROVED("Đã duyệt", "success"),
    REJECTED("Từ chối", "danger"),
    CANCELLED("Đã hủy", "secondary");

    private final String label;
    private final String badgeClass;
}
