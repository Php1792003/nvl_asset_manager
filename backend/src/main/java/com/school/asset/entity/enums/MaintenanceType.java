// backend/src/main/java/com/school/asset/entity/enums/MaintenanceType.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MaintenanceType {
    REPAIR("Sửa chữa", "danger"),
    INSPECTION("Kiểm tra định kỳ", "info"),
    UPGRADE("Nâng cấp", "primary");

    private final String label;
    private final String badgeClass;
}
