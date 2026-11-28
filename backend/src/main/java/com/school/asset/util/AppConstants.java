// backend/src/main/java/com/school/asset/util/AppConstants.java
package com.school.asset.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Application-wide constants (time zone, date formats, roles, sequence names).
 */
public final class AppConstants {

    public static final String TIMEZONE_ID = "Asia/Ho_Chi_Minh";
    public static final ZoneId ZONE = ZoneId.of(TIMEZONE_ID);

    public static final String DATE_PATTERN = "dd/MM/yyyy";
    public static final String DATETIME_PATTERN = "dd/MM/yyyy HH:mm";
    public static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern(DATE_PATTERN);
    public static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ofPattern(DATETIME_PATTERN);

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_MANAGER = "MANAGER";
    public static final String ROLE_TEACHER = "TEACHER";

    public static final String ASSET_SEQUENCE_PREFIX = "ASSET_";
    public static final String INVENTORY_SEQUENCE_PREFIX = "INVENTORY_";

    public static final int DEFAULT_PAGE_SIZE = 20;

    private AppConstants() {
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE);
    }
}
