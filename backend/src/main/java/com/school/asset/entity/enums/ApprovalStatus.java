// backend/src/main/java/com/school/asset/entity/enums/ApprovalStatus.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ApprovalStatus {
    PENDING_EMAIL("Chờ xác nhận email", "info"),
    PENDING_APPROVAL("Chờ BGH duyệt", "warning"),
    APPROVED("Đã phê duyệt", "success"),
    REJECTED("Đã từ chối", "danger");

    private final String label;
    private final String badgeClass;
}
