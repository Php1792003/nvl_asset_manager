// backend/src/main/java/com/school/asset/dto/LoanReturnResult.java
package com.school.asset.dto;

import com.school.asset.entity.DamageReport;
import com.school.asset.entity.Loan;
import com.school.asset.entity.ProcurementRequest;
import com.school.asset.entity.enums.DamagedReturnAction;

/**
 * Structured outcome returned by {@link com.school.asset.service.LoanService#returnLoanWithOutcome}
 * so the controller can redirect to repair creation or display complete action feedback.
 */
public record LoanReturnResult(
        Loan loan,
        DamageReport damageReport,
        ProcurementRequest disposalRequest,
        DamagedReturnAction actionTaken,
        boolean notifiedAdmins
) {
}
