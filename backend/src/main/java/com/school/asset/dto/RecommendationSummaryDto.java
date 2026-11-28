// backend/src/main/java/com/school/asset/dto/RecommendationSummaryDto.java
package com.school.asset.dto;

import com.school.asset.entity.Asset;

import java.math.BigDecimal;
import java.util.List;

/**
 * Aggregated view model for the "Đề xuất bảo trì & mua sắm" page.
 */
public record RecommendationSummaryDto(
        int totalAtRisk,
        int needsMaintenanceCount,
        int retireRecommendedCount,
        BigDecimal totalEstimatedMaintenanceCost,
        BigDecimal totalEstimatedReplacementCost,
        List<CategoryGroup> categoryGroups,
        List<AssetRiskItem> assetItems
) {
    public record CategoryGroup(
            Long categoryId,
            String categoryName,
            int totalAtRisk,
            int maintenanceCount,
            int retireCount,
            BigDecimal estimatedMaintenanceCost,
            BigDecimal estimatedReplacementCost
    ) {
    }

    public record AssetRiskItem(
            Asset asset,
            String recommendedAction,
            BigDecimal estimatedCost,
            List<String> riskFactors
    ) {
    }
}
