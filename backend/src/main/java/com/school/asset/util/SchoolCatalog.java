// backend/src/main/java/com/school/asset/util/SchoolCatalog.java
package com.school.asset.util;

import java.util.List;

/**
 * Official school campus list and 2026-2027 Vietnamese lower-secondary (THCS) curriculum
 * subjects according to MOET Circular 32/2018/TT-BGDDT (CT GDPT 2018).
 */
public final class SchoolCatalog {

    private SchoolCatalog() {
    }

    public static final List<String> CAMPUSES = List.of(
            "Điểm trường chính",
            "Phân hiệu 1",
            "Phân hiệu 2"
    );

    /**
     * Full official list of compulsory, integrated, elective subjects and educational activities
     * at THCS level for school year 2026-2027 (CT GDPT 2018).
     */
    public static final List<String> THCS_SUBJECTS_2026_2027 = List.of(
            "Ngữ văn",
            "Toán",
            "Ngoại ngữ 1 (Tiếng Anh)",
            "Ngoại ngữ 2",
            "Giáo dục công dân",
            "Lịch sử và Địa lí",
            "Khoa học tự nhiên (Vật lí - Hóa học - Sinh học)",
            "Công nghệ",
            "Tin học",
            "Giáo dục thể chất",
            "Nghệ thuật (Âm nhạc)",
            "Nghệ thuật (Mĩ thuật)",
            "Hoạt động trải nghiệm, hướng nghiệp",
            "Nội dung giáo dục của địa phương",
            "Tiếng dân tộc thiểu số"
    );

    /**
     * Maps a THCS teaching subject to the matching school department code seeded in data.sql.
     */
    public static String resolveDepartmentCodeForSubject(String subject) {
        if (subject == null || subject.isBlank()) {
            return null;
        }
        return switch (subject.trim()) {
            case "Toán", "Tin học" -> "TOANTIN";
            case "Khoa học tự nhiên (Vật lí - Hóa học - Sinh học)", "Công nghệ" -> "KHTN";
            case "Lịch sử và Địa lí", "Nghệ thuật (Âm nhạc)", "Nghệ thuật (Mĩ thuật)",
                    "Nội dung giáo dục của địa phương" -> "SUDIA";
            case "Ngữ văn", "Giáo dục công dân", "Tiếng dân tộc thiểu số" -> "VANGDCD";
            case "Ngoại ngữ 1 (Tiếng Anh)", "Ngoại ngữ 2" -> "NGOAINGU";
            case "Giáo dục thể chất", "Hoạt động trải nghiệm, hướng nghiệp" -> "GDTC";
            default -> null;
        };
    }
}
