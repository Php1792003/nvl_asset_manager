// backend/src/main/java/com/school/asset/entity/enums/DamageCause.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum DamageCause {
    WEAR_AND_TEAR("Hao mòn tự nhiên / Lỗi kỹ thuật", false),
    USER_FAULT("Lỗi sử dụng / Tác động bên ngoài", true),
    MISSING_ACCESSORY("Thiếu phụ kiện / linh kiện đi kèm", true),
    UNKNOWN("Chưa rõ nguyên nhân (Cần kiểm tra)", false);

    private final String label;
    private final boolean escalateToAdmin;
}
