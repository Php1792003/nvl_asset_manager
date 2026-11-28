// backend/src/main/java/com/school/asset/controller/DashboardController.java
package com.school.asset.controller;

import com.school.asset.entity.Asset;
import com.school.asset.entity.Loan;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.DamageStatus;
import com.school.asset.entity.enums.HealthLevel;
import com.school.asset.entity.enums.LoanStatus;
import com.school.asset.entity.enums.RiskLevel;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.DamageReportRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.security.CustomUserDetails;
import com.school.asset.security.SecurityUtils;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDate;
import java.util.List;

/**
 * Dashboard entry controller.
 * Stage 2 provides live KPI cards and attention lists; Stage 8 expands this with full Chart.js analytics.
 */
@Controller
@RequiredArgsConstructor
public class DashboardController {

    private final AssetRepository assetRepository;
    private final LoanRepository loanRepository;
    private final DamageReportRepository damageReportRepository;

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        CustomUserDetails currentUser = SecurityUtils.requireCurrentUser();
        LocalDate today = AppConstants.today();
        model.addAttribute("today", today);

        if (currentUser.isManagerOrAdmin()) {
            long totalAssets = assetRepository.countByDeletedFalse();
            long availableAssets = assetRepository.countByDeletedFalseAndStatus(AssetStatus.AVAILABLE);
            long onLoanAssets = assetRepository.countByDeletedFalseAndStatus(AssetStatus.ON_LOAN);
            long maintenanceAssets = assetRepository.countByDeletedFalseAndStatus(AssetStatus.MAINTENANCE);
            long brokenAssets = assetRepository.countByDeletedFalseAndStatus(AssetStatus.BROKEN);
            long overdueLoansCount = loanRepository.countByReturnedAtIsNullAndDueDateBefore(today);
            long openDamageReports = damageReportRepository.countByStatusIn(
                    List.of(DamageStatus.OPEN, DamageStatus.IN_PROGRESS));

            List<Loan> overdueLoans = loanRepository.findAllOverdueLoans(LoanStatus.OVERDUE, today);
            List<Asset> attentionAssets = assetRepository.findAttentionAssets(
                    AssetStatus.RETIRED,
                    List.of(HealthLevel.NEEDS_MAINTENANCE, HealthLevel.RETIRE),
                    RiskLevel.HIGH);

            model.addAttribute("totalAssets", totalAssets);
            model.addAttribute("availableAssets", availableAssets);
            model.addAttribute("onLoanAssets", onLoanAssets);
            model.addAttribute("maintenanceAssets", maintenanceAssets);
            model.addAttribute("brokenAssets", brokenAssets);
            model.addAttribute("overdueLoansCount", overdueLoansCount);
            model.addAttribute("openDamageReports", openDamageReports);
            model.addAttribute("overdueLoans", overdueLoans.stream().limit(8).toList());
            model.addAttribute("attentionAssets", attentionAssets.stream().limit(8).toList());
        } else {
            List<Loan> myActiveLoans = loanRepository.findByBorrowerIdAndReturnedAtIsNullOrderByDueDateAsc(
                    currentUser.getId());
            long myOverdueCount = myActiveLoans.stream()
                    .filter(l -> l.overdueDaysAt(today) > 0)
                    .count();
            long myDueSoonCount = myActiveLoans.stream()
                    .filter(l -> {
                        long days = l.daysUntilDue(today);
                        return days >= 0 && days <= 2;
                    })
                    .count();
            long myDamageReportsCount = damageReportRepository.findByReportedByIdOrderByCreatedAtDesc(
                    currentUser.getId()).size();

            model.addAttribute("myActiveLoans", myActiveLoans);
            model.addAttribute("myActiveCount", myActiveLoans.size());
            model.addAttribute("myOverdueCount", myOverdueCount);
            model.addAttribute("myDueSoonCount", myDueSoonCount);
            model.addAttribute("myDamageReportsCount", myDamageReportsCount);
        }

        return "dashboard/index";
    }
}
