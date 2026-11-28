// backend/src/main/java/com/school/asset/entity/enums/ConditionLevel.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ConditionLevel {
    GOOD("Tốt", "success", 0),
    FAIR("Khá", "info", 5),
    POOR("Kém", "warning", 15),
    DAMAGED("Hư hỏng", "danger", 30);

    private final String label;
    private final String badgeClass;
    /** Penalty used by the rule-based health score (section 6.1). */
    private final int healthPenalty;
}
