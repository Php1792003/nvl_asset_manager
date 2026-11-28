// backend/src/main/java/com/school/asset/dto/InventoryScanResponse.java
package com.school.asset.dto;

/**
 * JSON payload returned after scanning an asset QR/code during an inventory session.
 */
public record InventoryScanResponse(
        boolean success,
        boolean duplicate,
        String message,
        String assetCode,
        String assetName,
        String result,
        String resultLabel,
        String resultBadgeClass,
        String registeredLocationName,
        int expectedCount,
        int presentCount,
        int pendingCount,
        int wrongLocationCount,
        int extraCount
) {
}
