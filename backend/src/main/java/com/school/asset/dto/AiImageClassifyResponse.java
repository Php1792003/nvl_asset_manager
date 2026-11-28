// backend/src/main/java/com/school/asset/dto/AiImageClassifyResponse.java
package com.school.asset.dto;

/**
 * Response for optional image damage classification ({@code POST /api/classify-image}).
 */
public record AiImageClassifyResponse(
        String label,
        Double confidence,
        boolean available
) {
    public static AiImageClassifyResponse unavailable() {
        return new AiImageClassifyResponse(null, null, false);
    }
}
