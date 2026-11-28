// backend/src/main/java/com/school/asset/entity/enums/HealthLevel.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum HealthLevel {
    GOOD("Tốt", "success"),
    WATCH("Cần theo dõi", "info"),
    NEEDS_MAINTENANCE("Cần bảo trì", "warning"),
    RETIRE("Đề xuất thanh lý", "danger");

    private final String label;
    private final String badgeClass;

    /** Maps a 0-100 score to a level: >=80 GOOD, 60-79 WATCH, 40-59 NEEDS_MAINTENANCE, <40 RETIRE. */
    public static HealthLevel fromScore(int score) {
        if (score >= 80) {
            return GOOD;
        }
        if (score >= 60) {
            return WATCH;
        }
        if (score >= 40) {
            return NEEDS_MAINTENANCE;
        }
        return RETIRE;
    }
}
