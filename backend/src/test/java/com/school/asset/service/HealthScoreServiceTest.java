// backend/src/test/java/com/school/asset/service/HealthScoreServiceTest.java
package com.school.asset.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.asset.dto.AiPredictFailureRequest;
import com.school.asset.dto.AiPredictFailureResponse;
import com.school.asset.entity.Asset;
import com.school.asset.entity.Category;
import com.school.asset.entity.HealthHistory;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.HealthLevel;
import com.school.asset.entity.enums.MaintenanceType;
import com.school.asset.entity.enums.PredictionSource;
import com.school.asset.entity.enums.RiskLevel;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.DamageReportRepository;
import com.school.asset.repository.HealthHistoryRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.MaintenanceRecordRepository;
import com.school.asset.util.AppConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HealthScoreServiceTest {

    @Mock
    private AssetRepository assetRepository;
    @Mock
    private LoanRepository loanRepository;
    @Mock
    private MaintenanceRecordRepository maintenanceRecordRepository;
    @Mock
    private DamageReportRepository damageReportRepository;
    @Mock
    private HealthHistoryRepository healthHistoryRepository;
    @Mock
    private AiClient aiClient;

    private HealthScoreService healthScoreService;

    @BeforeEach
    void setUp() {
        healthScoreService = new HealthScoreService(
                assetRepository,
                loanRepository,
                maintenanceRecordRepository,
                damageReportRepository,
                healthHistoryRepository,
                aiClient,
                new ObjectMapper()
        );
    }

    @Test
    @DisplayName("Brand-new asset in GOOD condition with no incidents scores 100 (GOOD)")
    void computeRuleBasedScore_brandNewAsset_returns100Good() {
        HealthScoreService.RuleScoreResult result = healthScoreService.computeRuleBasedScore(
                0.0, 6, 0, 0, ConditionLevel.GOOD, 0);

        assertThat(result.score()).isEqualTo(100);
        assertThat(result.level()).isEqualTo(HealthLevel.GOOD);
        assertThat(result.riskLevel()).isEqualTo(RiskLevel.LOW);
    }

    @Test
    @DisplayName("Formula subtracts age, repairs, damage reports, condition, and late returns accurately")
    void computeRuleBasedScore_mixedPenalties_matchesExactFormula() {
        // age: (3/6)*30 = 15, repairs: 2*8 = 16, damages: 1*5 = 5, FAIR = 5, late: 2*2 = 4 -> 100 - 45 = 55
        HealthScoreService.RuleScoreResult result = healthScoreService.computeRuleBasedScore(
                3.0, 6, 2, 1, ConditionLevel.FAIR, 2);

        assertThat(result.score()).isEqualTo(55);
        assertThat(result.level()).isEqualTo(HealthLevel.NEEDS_MAINTENANCE);
    }

    @Test
    @DisplayName("Individual penalty caps and final clamp [0, 100] are enforced")
    void computeRuleBasedScore_extremePenalties_clampedToZeroRetire() {
        // Caps: age=30, repair=30, damage=20, DAMAGED=30, late=10 => total 120 => clamped to 0
        HealthScoreService.RuleScoreResult result = healthScoreService.computeRuleBasedScore(
                20.0, 5, 10, 10, ConditionLevel.DAMAGED, 12);

        assertThat(result.score()).isEqualTo(0);
        assertThat(result.level()).isEqualTo(HealthLevel.RETIRE);
        assertThat(result.riskLevel()).isEqualTo(RiskLevel.HIGH);
    }

    @Test
    @DisplayName("HealthLevel boundaries map 80->GOOD, 60..79->WATCH, 40..59->NEEDS_MAINTENANCE, <40->RETIRE")
    void healthLevelThresholds_areExact() {
        assertThat(HealthLevel.fromScore(80)).isEqualTo(HealthLevel.GOOD);
        assertThat(HealthLevel.fromScore(79)).isEqualTo(HealthLevel.WATCH);
        assertThat(HealthLevel.fromScore(60)).isEqualTo(HealthLevel.WATCH);
        assertThat(HealthLevel.fromScore(59)).isEqualTo(HealthLevel.NEEDS_MAINTENANCE);
        assertThat(HealthLevel.fromScore(40)).isEqualTo(HealthLevel.NEEDS_MAINTENANCE);
        assertThat(HealthLevel.fromScore(39)).isEqualTo(HealthLevel.RETIRE);
    }

    @Test
    @DisplayName("recalculateForAsset uses Layer 2 AI prediction when FastAPI service responds")
    void recalculateForAsset_whenAiAvailable_persistsAiPredictionAndHistory() {
        Asset asset = buildSampleAsset(1L, 4, ConditionLevel.POOR);
        stubAssetMetrics(asset, 2L, 1L, 1L, 3L);

        AiPredictFailureResponse aiResp = new AiPredictFailureResponse(
                0.78, "HIGH", List.of("Sửa chữa nhiều lần", "Tình trạng Kém"));
        when(aiClient.predictFailure(any(AiPredictFailureRequest.class))).thenReturn(Optional.of(aiResp));

        Optional<Asset> updatedOpt = healthScoreService.recalculateForAsset(1L);

        assertThat(updatedOpt).isPresent();
        Asset updated = updatedOpt.get();
        assertThat(updated.getPredictionSource()).isEqualTo(PredictionSource.AI);
        assertThat(updated.getRiskLevel()).isEqualTo(RiskLevel.HIGH);
        assertThat(updated.getFailureProbability()).isEqualByComparingTo(new BigDecimal("0.7800"));
        assertThat(updated.getRiskFactors()).contains("Sửa chữa nhiều lần");

        ArgumentCaptor<HealthHistory> historyCaptor = ArgumentCaptor.forClass(HealthHistory.class);
        verify(healthHistoryRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getSource()).isEqualTo(PredictionSource.AI);
        assertThat(historyCaptor.getValue().getScore()).isEqualTo(updated.getHealthScore());
    }

    @Test
    @DisplayName("recalculateForAsset falls back cleanly to Layer 1 RULE when AI service is unavailable")
    void recalculateForAsset_whenAiOffline_fallsBackToRuleLayer() {
        Asset asset = buildSampleAsset(2L, 3, ConditionLevel.FAIR);
        stubAssetMetrics(asset, 1L, 1L, 0L, 2L);
        when(aiClient.predictFailure(any(AiPredictFailureRequest.class))).thenReturn(Optional.empty());

        Optional<Asset> updatedOpt = healthScoreService.recalculateForAsset(2L);

        assertThat(updatedOpt).isPresent();
        Asset updated = updatedOpt.get();
        assertThat(updated.getPredictionSource()).isEqualTo(PredictionSource.RULE);
        assertThat(updated.getHealthScore()).isNotNull().isBetween(0, 100);
        assertThat(updated.getHealthLevel()).isNotNull();
        assertThat(updated.getFailureProbability()).isNotNull();

        ArgumentCaptor<HealthHistory> historyCaptor = ArgumentCaptor.forClass(HealthHistory.class);
        verify(healthHistoryRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getSource()).isEqualTo(PredictionSource.RULE);
    }

    private Asset buildSampleAsset(Long id, int yearsOld, ConditionLevel condition) {
        Category cat = new Category();
        cat.setId(1L);
        cat.setName("Máy chiếu");
        cat.setDefaultLifespanYears(6);
        cat.setDefaultLoanDays(7);

        Asset asset = new Asset();
        asset.setId(id);
        asset.setAssetCode("TB-2026-0000" + id);
        asset.setName("Máy chiếu thử nghiệm");
        asset.setCategory(cat);
        asset.setConditionLevel(condition);
        asset.setPurchaseDate(AppConstants.today().minusYears(yearsOld));
        return asset;
    }

    private void stubAssetMetrics(Asset asset, long repairs12m, long damages12m, long late6m, long loans90d) {
        Long id = asset.getId();
        when(assetRepository.findByIdAndDeletedFalse(id)).thenReturn(Optional.of(asset));
        when(maintenanceRecordRepository.countByAssetIdAndTypeAndPerformedAtAfter(
                eq(id), eq(MaintenanceType.REPAIR), any(LocalDateTime.class))).thenReturn(repairs12m);
        when(damageReportRepository.countByAssetIdAndCreatedAtAfter(
                eq(id), any(LocalDateTime.class))).thenReturn(damages12m);
        when(loanRepository.countByAssetIdAndReturnedAtAfterAndLateDaysGreaterThan(
                eq(id), any(LocalDateTime.class), anyInt())).thenReturn(late6m);
        when(loanRepository.countByAssetIdAndIssuedAtAfter(
                eq(id), any(LocalDateTime.class))).thenReturn(loans90d);
        when(loanRepository.findFirstByAssetIdAndReturnedAtIsNotNullOrderByReturnedAtDesc(id))
                .thenReturn(Optional.empty());
        when(loanRepository.findByAssetIdAndReturnedAtIsNotNull(id))
                .thenReturn(Collections.emptyList());
        when(assetRepository.save(any(Asset.class))).thenAnswer(inv -> inv.getArgument(0));
    }
}
