// backend/src/main/java/com/school/asset/entity/enums/PredictionSource.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PredictionSource {
    AI("Mô hình AI"),
    RULE("Công thức quy tắc");

    private final String label;
}
