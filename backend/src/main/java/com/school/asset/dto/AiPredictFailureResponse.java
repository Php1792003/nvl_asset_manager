// backend/src/main/java/com/school/asset/dto/AiPredictFailureResponse.java
package com.school.asset.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Prediction returned by FastAPI {@code POST /api/predict-failure}.
 */
public record AiPredictFailureResponse(
        @JsonProperty("failure_probability_30d") Double failureProbability30d,
        @JsonProperty("risk_level") String riskLevel,
        @JsonProperty("top_factors") List<String> topFactors
) {
}
