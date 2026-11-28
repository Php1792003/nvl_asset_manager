// backend/src/main/java/com/school/asset/entity/enums/AssetStatus.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AssetStatus {
    AVAILABLE("Sẵn sàng", "success", "bi-check-circle"),
    ON_LOAN("Đang mượn", "primary", "bi-box-arrow-up-right"),
    MAINTENANCE("Đang bảo trì", "warning", "bi-tools"),
    BROKEN("Hỏng", "danger", "bi-exclamation-octagon"),
    RETIRED("Đã thanh lý", "secondary", "bi-archive");

    private final String label;
    private final String badgeClass;
    private final String icon;
}
