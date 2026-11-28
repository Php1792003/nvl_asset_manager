// backend/src/main/java/com/school/asset/service/HealthScoreService.java
package com.school.asset.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.asset.dto.AiPredictFailureRequest;
import com.school.asset.dto.AiPredictFailureResponse;
import com.school.asset.entity.Asset;
import com.school.asset.entity.HealthHistory;
import com.school.asset.entity.Loan;
import com.school.asset.entity.MaintenanceRecord;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.HealthLevel;
import com.school.asset.entity.enums.MaintenanceStatus;
import com.school.asset.entity.enums.MaintenanceType;
import com.school.asset.entity.enums.PredictionSource;
import com.school.asset.entity.enums.RiskLevel;
import com.school.asset.event.AssetHealthRecalculateEvent;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.DamageReportRepository;
import com.school.asset.repository.HealthHistoryRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.MaintenanceRecordRepository;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Layer 1 deterministic asset health scoring (0-100) + Layer 2 FastAPI AI failure risk integration
 * with automatic fallback to Layer 1 whenever the AI service is unreachable.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HealthScoreService {

    private final AssetRepository assetRepository;
    private final LoanRepository loanRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final DamageReportRepository damageReportRepository;
    private final HealthHistoryRepository healthHistoryRepository;
    private final AiClient aiClient;
    private final ObjectMapper objectMapper;

    /**
     * Pure Layer 1 rule-based health score formula (Section 6.1):
     * <pre>
     * score = 100
     * score -= min(30, (age_years / lifespan_years) * 30)
     * score -= min(30, repair_count_12m * 8)
     * score -= min(20, damage_reports_12m * 5)
     * score -= penalty(latest_condition)          // GOOD 0, FAIR 5, POOR 15, DAMAGED 30
     * score -= min(10, late_returns_6m * 2)
     * score = clamp(score, 0, 100)
     * </pre>
     */
    public RuleScoreResult computeRuleBasedScore(double ageYears,
                                                 int expectedLifespanYears,
                                                 long repairCount12m,
                                                 long damageReports12m,
                                                 ConditionLevel latestCondition,
                                                 long lateReturns6m) {
        double safeAge = Math.max(0.0, ageYears);
        double agePenalty = expectedLifespanYears > 0
                ? Math.min(30.0, (safeAge / expectedLifespanYears) * 30.0)
                : 0.0;
        double repairPenalty = Math.min(30.0, Math.max(0L, repairCount12m) * 8.0);
        double damagePenalty = Math.min(20.0, Math.max(0L, damageReports12m) * 5.0);
        double conditionPenalty = latestCondition != null ? latestCondition.getHealthPenalty() : 0.0;
        double latePenalty = Math.min(10.0, Math.max(0L, lateReturns6m) * 2.0);

        double raw = 100.0 - agePenalty - repairPenalty - damagePenalty - conditionPenalty - latePenalty;
        int score = (int) Math.round(Math.max(0.0, Math.min(100.0, raw)));
        HealthLevel level = HealthLevel.fromScore(score);

        // Fallback failure probability derived from health deficit
        double fallbackProb = Math.max(0.02, Math.min(0.98, (100.0 - score) / 100.0));
        RiskLevel riskLevel = RiskLevel.fromProbability(fallbackProb);

        List<String> factors = new ArrayList<>();
        if (expectedLifespanYears > 0 && safeAge / expectedLifespanYears >= 0.7) {
            int pct = (int) Math.round((safeAge / expectedLifespanYears) * 100.0);
            factors.add("Tuổi thiết bị đạt " + pct + "% tuổi thọ kỳ vọng (" + expectedLifespanYears + " năm)");
        }
        if (repairCount12m > 0) {
            factors.add("Đã sửa chữa " + repairCount12m + " lần trong 12 tháng gần nhất");
        }
        if (damageReports12m > 0) {
            factors.add("Có " + damageReports12m + " lượt báo hỏng trong 12 tháng gần nhất");
        }
        if (latestCondition != null && latestCondition != ConditionLevel.GOOD) {
            factors.add("Tình trạng gần nhất: " + latestCondition.getLabel());
        }
        if (lateReturns6m > 0) {
            factors.add("Bị trả trễ " + lateReturns6m + " lần trong 6 tháng qua");
        }
        if (factors.isEmpty()) {
            factors.add("Thiết bị hoạt động ổn định, chưa ghi nhận yếu tố rủi ro đáng kể");
        }

        return new RuleScoreResult(score, level, fallbackProb, riskLevel, factors);
    }

    /**
     * Async event hook invoked after loan returns, damage reports, or maintenance updates commit.
     */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAssetHealthEvent(AssetHealthRecalculateEvent event) {
        if (event == null || event.assetId() == null) {
            return;
        }
        try {
            recalculateForAsset(event.assetId());
        } catch (Exception ex) {
            log.warn("Failed async health recalculation for asset {} ({}): {}",
                    event.assetId(), event.reason(), ex.getMessage());
        }
    }

    /**
     * Recalculates Layer 1 score and attempts Layer 2 AI prediction for one asset,
     * persisting results on {@link Asset} and appending a {@link HealthHistory} record.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<Asset> recalculateForAsset(Long assetId) {
        Optional<Asset> assetOpt = assetRepository.findByIdAndDeletedFalse(assetId);
        if (assetOpt.isEmpty()) {
            return Optional.empty();
        }
        Asset asset = assetOpt.get();
        LocalDate today = AppConstants.today();
        LocalDateTime now = AppConstants.now();

        double ageYears = asset.ageInYears(today);
        int lifespanYears = asset.getCategory() != null && asset.getCategory().getDefaultLifespanYears() != null
                ? asset.getCategory().getDefaultLifespanYears()
                : 5;

        long repairCount12m = maintenanceRecordRepository.countByAssetIdAndTypeAndPerformedAtAfter(
                assetId, MaintenanceType.REPAIR, now.minusMonths(12));
        long damageReports12m = damageReportRepository.countByAssetIdAndCreatedAtAfter(
                assetId, now.minusMonths(12));
        long lateReturns6m = loanRepository.countByAssetIdAndReturnedAtAfterAndLateDaysGreaterThan(
                assetId, now.minusMonths(6), 0);
        long loanCount90d = loanRepository.countByAssetIdAndIssuedAtAfter(
                assetId, now.minusDays(90));

        ConditionLevel latestCondition = resolveLatestCondition(asset);
        double avgLoanDays = computeAverageLoanDays(asset);

        RuleScoreResult ruleResult = computeRuleBasedScore(
                ageYears, lifespanYears, repairCount12m, damageReports12m, latestCondition, lateReturns6m);

        // Layer 2: Call FastAPI AI service (fallback cleanly to Layer 1 on error)
        AiPredictFailureRequest aiRequest = new AiPredictFailureRequest(
                round2(ageYears),
                lifespanYears,
                loanCount90d,
                repairCount12m,
                damageReports12m,
                latestCondition.name(),
                round2(avgLoanDays),
                asset.getCategory() != null ? asset.getCategory().getName() : "Khác"
        );

        Optional<AiPredictFailureResponse> aiOpt = aiClient.predictFailure(aiRequest);

        BigDecimal failureProbability;
        RiskLevel riskLevel;
        List<String> factors;
        PredictionSource source;

        if (aiOpt.isPresent()) {
            AiPredictFailureResponse ai = aiOpt.get();
            double prob = Math.max(0.0, Math.min(1.0, ai.failureProbability30d()));
            failureProbability = BigDecimal.valueOf(prob).setScale(4, RoundingMode.HALF_UP);
            riskLevel = parseRiskLevel(ai.riskLevel(), prob);
            factors = (ai.topFactors() != null && !ai.topFactors().isEmpty())
                    ? ai.topFactors()
                    : ruleResult.factors();
            source = PredictionSource.AI;
        } else {
            failureProbability = BigDecimal.valueOf(ruleResult.fallbackProbability()).setScale(4, RoundingMode.HALF_UP);
            riskLevel = ruleResult.riskLevel();
            factors = ruleResult.factors();
            source = PredictionSource.RULE;
        }

        asset.setHealthScore(ruleResult.score());
        asset.setHealthLevel(ruleResult.level());
        asset.setHealthUpdatedAt(now);
        asset.setFailureProbability(failureProbability);
        asset.setRiskLevel(riskLevel);
        asset.setRiskFactors(serializeFactors(factors));
        asset.setPredictionSource(source);
        asset.setPredictionUpdatedAt(now);
        Asset saved = assetRepository.save(asset);

        HealthHistory history = new HealthHistory();
        history.setAsset(saved);
        history.setScore(ruleResult.score());
        history.setLevel(ruleResult.level());
        history.setFailureProbability(failureProbability);
        history.setSource(source);
        history.setComputedAt(now);
        healthHistoryRepository.save(history);

        return Optional.of(saved);
    }

    /**
     * Recalculates health scores for all active (non-deleted, non-retired) assets.
     */
    public int recalculateAllActiveAssets() {
        List<Asset> assets = assetRepository.findByDeletedFalseAndStatusNotOrderByAssetCodeAsc(AssetStatus.RETIRED);
        int updated = 0;
        for (Asset asset : assets) {
            try {
                if (recalculateForAsset(asset.getId()).isPresent()) {
                    updated++;
                }
            } catch (Exception ex) {
                log.error("Failed health score computation for asset {}: {}", asset.getAssetCode(), ex.getMessage());
            }
        }
        log.info("Recalculated health scores for {}/{} active assets", updated, assets.size());
        return updated;
    }

    /**
     * Computes initial scores on startup only for active assets that have not been scored yet.
     */
    public int recalculateUnscoredAssets() {
        List<Asset> assets = assetRepository.findByDeletedFalseAndStatusNotOrderByAssetCodeAsc(AssetStatus.RETIRED);
        int updated = 0;
        for (Asset asset : assets) {
            if (asset.getHealthScore() == null || asset.getFailureProbability() == null) {
                try {
                    if (recalculateForAsset(asset.getId()).isPresent()) {
                        updated++;
                    }
                } catch (Exception ex) {
                    log.warn("Startup health compute failed for {}: {}", asset.getAssetCode(), ex.getMessage());
                }
            }
        }
        return updated;
    }

    private ConditionLevel resolveLatestCondition(Asset asset) {
        Optional<Loan> lastReturn = loanRepository
                .findFirstByAssetIdAndReturnedAtIsNotNullOrderByReturnedAtDesc(asset.getId());
        if (lastReturn.isEmpty() || lastReturn.get().getConditionOnReturn() == null) {
            return asset.getConditionLevel() != null ? asset.getConditionLevel() : ConditionLevel.GOOD;
        }

        // If a completed maintenance occurred AFTER the last return, honor the post-repair condition
        LocalDateTime lastReturnTime = lastReturn.get().getReturnedAt();
        List<MaintenanceRecord> maintenances = maintenanceRecordRepository
                .findByAssetIdOrderByPerformedAtDesc(asset.getId());
        for (MaintenanceRecord m : maintenances) {
            if (m.getStatus() == MaintenanceStatus.COMPLETED
                    && m.getCompletedAt() != null
                    && m.getCompletedAt().isAfter(lastReturnTime)
                    && m.getResultCondition() != null) {
                return m.getResultCondition();
            }
        }
        return lastReturn.get().getConditionOnReturn();
    }

    private double computeAverageLoanDays(Asset asset) {
        List<Loan> returnedLoans = loanRepository.findByAssetIdAndReturnedAtIsNotNull(asset.getId());
        if (returnedLoans.isEmpty()) {
            return asset.getCategory() != null && asset.getCategory().getDefaultLoanDays() != null
                    ? asset.getCategory().getDefaultLoanDays()
                    : 7.0;
        }
        double totalDays = 0.0;
        for (Loan l : returnedLoans) {
            long hours = Math.max(1L, Duration.between(l.getIssuedAt(), l.getReturnedAt()).toHours());
            totalDays += hours / 24.0;
        }
        return totalDays / returnedLoans.size();
    }

    private RiskLevel parseRiskLevel(String raw, double prob) {
        if (raw != null) {
            try {
                return RiskLevel.valueOf(raw.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                // fall back to probability threshold
            }
        }
        return RiskLevel.fromProbability(prob);
    }

    private String serializeFactors(List<String> factors) {
        try {
            return objectMapper.writeValueAsString(factors);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }

    public record RuleScoreResult(
            int score,
            HealthLevel level,
            double fallbackProbability,
            RiskLevel riskLevel,
            List<String> factors
    ) {
    }
}
