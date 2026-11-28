// backend/src/main/java/com/school/asset/entity/enums/InventoryStatus.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum InventoryStatus {
    IN_PROGRESS("Đang kiểm kê", "warning"),
    COMPLETED("Đã hoàn tất", "success"),
    CANCELLED("Đã hủy", "secondary");

    private final String label;
    private final String badgeClass;
}
