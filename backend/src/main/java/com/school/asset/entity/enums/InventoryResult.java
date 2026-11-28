// backend/src/main/java/com/school/asset/entity/enums/InventoryResult.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Result of one inventory line.
 * PRESENT: expected at this location and scanned.
 * MISSING: expected at this location but not scanned when the session completed.
 * WRONG_LOCATION: scanned here but registered at another location.
 * EXTRA: scanned here but not expected anywhere (retired, deleted or without location).
 */
@Getter
@RequiredArgsConstructor
public enum InventoryResult {
    PENDING("Chưa quét", "secondary"),
    PRESENT("Đủ", "success"),
    MISSING("Thiếu", "danger"),
    EXTRA("Thừa", "info"),
    WRONG_LOCATION("Sai vị trí", "warning");

    private final String label;
    private final String badgeClass;
}
