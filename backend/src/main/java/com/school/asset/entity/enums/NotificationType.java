// backend/src/main/java/com/school/asset/entity/enums/NotificationType.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum NotificationType {
    DUE_SOON("Sắp đến hạn", "warning", "bi-alarm"),
    OVERDUE("Quá hạn", "danger", "bi-exclamation-triangle"),
    DAMAGE("Báo hỏng", "danger", "bi-wrench-adjustable"),
    SYSTEM("Hệ thống", "secondary", "bi-info-circle"),
    LOAN("Cấp phát / trả", "primary", "bi-box-seam"),
    EXTENSION("Gia hạn", "info", "bi-calendar-plus");

    private final String label;
    private final String badgeClass;
    private final String icon;
}
