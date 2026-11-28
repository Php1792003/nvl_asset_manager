// backend/src/main/java/com/school/asset/dto/DashboardChartsDto.java
package com.school.asset.dto;

import java.util.List;

/**
 * Payload returned by {@code GET /api/dashboard/charts} for the 6 dashboard Chart.js visualizations.
 */
public record DashboardChartsDto(
        Series byStatus,
        Series byCategory,
        Series byHealthLevel,
        Series monthlyLoans,
        Series topDamagedAssets,
        TopLateBorrowers topLateBorrowers
) {
    public record Series(
            List<String> labels,
            List<Long> values,
            List<String> colors
    ) {
    }

    public record TopLateBorrowers(
            List<String> labels,
            List<Long> lateCounts,
            List<Long> totalLateDays
    ) {
    }
}
