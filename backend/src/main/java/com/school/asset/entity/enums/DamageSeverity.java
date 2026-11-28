// backend/src/main/java/com/school/asset/entity/enums/DamageSeverity.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum DamageSeverity {
    LOW("Nhẹ", "info"),
    MEDIUM("Trung bình", "warning"),
    HIGH("Nghiêm trọng", "danger");

    private final String label;
    private final String badgeClass;
}
