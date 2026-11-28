// backend/src/main/java/com/school/asset/dto/AiPredictFailureRequest.java
package com.school.asset.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Payload sent to FastAPI {@code POST /api/predict-failure}.
 */
public record AiPredictFailureRequest(
        @JsonProperty("age_years") double ageYears,
        @JsonProperty("lifespan_years") int lifespanYears,
        @JsonProperty("loan_count_90d") long loanCount90d,
        @JsonProperty("repair_count_12m") long repairCount12m,
        @JsonProperty("damage_reports_12m") long damageReports12m,
        @JsonProperty("last_condition") String lastCondition,
        @JsonProperty("avg_loan_days") double avgLoanDays,
        @JsonProperty("category") String category
) {
}
