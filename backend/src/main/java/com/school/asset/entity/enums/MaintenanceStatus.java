// backend/src/main/java/com/school/asset/entity/enums/MaintenanceStatus.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MaintenanceStatus {
    IN_PROGRESS("Đang thực hiện", "warning"),
    COMPLETED("Hoàn thành", "success");

    private final String label;
    private final String badgeClass;
}
