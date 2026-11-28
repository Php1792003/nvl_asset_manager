// backend/src/main/java/com/school/asset/event/AssetHealthRecalculateEvent.java
package com.school.asset.event;

/**
 * Domain event published whenever an asset's health score should be recalculated
 * (after loan return, damage report, or maintenance record).
 */
public record AssetHealthRecalculateEvent(Long assetId, String reason) {
}
