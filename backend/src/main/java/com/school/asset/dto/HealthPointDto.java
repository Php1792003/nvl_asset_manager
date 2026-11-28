// backend/src/main/java/com/school/asset/dto/HealthPointDto.java
package com.school.asset.dto;

import com.school.asset.entity.HealthHistory;
import com.school.asset.util.AppConstants;

import java.math.BigDecimal;

/**
 * Single time-series point for the asset health chart.
 */
public record HealthPointDto(
        String label,
        int score,
        String level,
        String levelLabel,
        BigDecimal failureProbability,
        String source
) {
    public static HealthPointDto from(HealthHistory h) {
        return new HealthPointDto(
                h.getComputedAt().format(AppConstants.DATE_FORMATTER),
                h.getScore(),
                h.getLevel().name(),
                h.getLevel().getLabel(),
                h.getFailureProbability(),
                h.getSource().name()
        );
    }
}
