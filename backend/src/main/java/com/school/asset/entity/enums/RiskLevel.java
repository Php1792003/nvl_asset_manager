// backend/src/main/java/com/school/asset/entity/enums/RiskLevel.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum RiskLevel {
    LOW("Thấp", "success"),
    MEDIUM("Trung bình", "warning"),
    HIGH("Cao", "danger");

    private final String label;
    private final String badgeClass;

    /** Fallback mapping from a failure probability (0..1). */
    public static RiskLevel fromProbability(double probability) {
        if (probability >= 0.6) {
            return HIGH;
        }
        if (probability >= 0.3) {
            return MEDIUM;
        }
        return LOW;
    }
}
