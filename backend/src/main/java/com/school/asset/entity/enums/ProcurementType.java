// backend/src/main/java/com/school/asset/entity/enums/ProcurementType.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ProcurementType {
    PURCHASE("Mua sắm", "primary"),
    DISPOSAL("Thanh lý", "danger"),
    MAINTENANCE("Bảo trì", "warning");

    private final String label;
    private final String badgeClass;
}
