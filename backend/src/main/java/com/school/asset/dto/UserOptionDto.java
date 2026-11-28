// backend/src/main/java/com/school/asset/dto/UserOptionDto.java
package com.school.asset.dto;

import com.school.asset.entity.User;

/**
 * Compact projection returned by borrower autocomplete search.
 */
public record UserOptionDto(
        Long id,
        String username,
        String fullName,
        String departmentName,
        String displayName,
        boolean hasOverdueLoan
) {
    public static UserOptionDto from(User user, boolean hasOverdueLoan) {
        String dept = user.getDepartment() != null ? user.getDepartment().getName() : "";
        return new UserOptionDto(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                dept,
                user.getDisplayName(),
                hasOverdueLoan
        );
    }
}
