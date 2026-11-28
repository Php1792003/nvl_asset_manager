// backend/src/main/java/com/school/asset/dto/QrPrintRequest.java
package com.school.asset.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * Parameters for batch QR label PDF generation on A4 sheets.
 */
@Getter
@Setter
public class QrPrintRequest {

    private List<Long> assetIds = new ArrayList<>();
    private Integer columns = 3;
    private Integer rows = 8;
    private Float marginMm = 8f;
    private Float gapMm = 2f;
    private boolean includeSchoolName = true;

    public int resolvedColumns() {
        int c = columns == null ? 3 : columns;
        return Math.max(1, Math.min(5, c));
    }

    public int resolvedRows() {
        int r = rows == null ? 8 : rows;
        return Math.max(1, Math.min(12, r));
    }

    public float resolvedMarginMm() {
        float m = marginMm == null ? 8f : marginMm;
        return Math.max(4f, Math.min(25f, m));
    }

    public float resolvedGapMm() {
        float g = gapMm == null ? 2f : gapMm;
        return Math.max(0f, Math.min(10f, g));
    }
}
