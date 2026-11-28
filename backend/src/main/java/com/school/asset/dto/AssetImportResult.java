// backend/src/main/java/com/school/asset/dto/AssetImportResult.java
package com.school.asset.dto;

import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

/**
 * Row-by-row summary of an Excel asset import operation.
 */
@Getter
public class AssetImportResult {

    private int totalRows;
    private int successCount;
    private final List<RowError> errors = new ArrayList<>();
    private final List<String> createdCodes = new ArrayList<>();

    public void incrementTotal() {
        this.totalRows++;
    }

    public void recordSuccess(String assetCode) {
        this.successCount++;
        this.createdCodes.add(assetCode);
    }

    public void recordError(int rowNumber, String assetName, String message) {
        this.errors.add(new RowError(rowNumber, assetName, message));
    }

    public int getErrorCount() {
        return errors.size();
    }

    public record RowError(int rowNumber, String assetName, String message) {
    }
}
