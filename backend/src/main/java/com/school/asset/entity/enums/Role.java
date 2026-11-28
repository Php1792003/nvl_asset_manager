// backend/src/main/java/com/school/asset/entity/enums/Role.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum Role {
    ADMIN("Ban giám hiệu", "danger"),
    MANAGER("Quản lý thiết bị", "primary"),
    TEACHER("Giáo viên/Nhân viên", "secondary");

    private final String label;
    private final String badgeClass;

    /** Spring Security authority name, e.g. ROLE_ADMIN. */
    public String getAuthority() {
        return "ROLE_" + name();
    }
}
