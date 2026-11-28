// backend/src/main/java/com/school/asset/service/DashboardService.java
package com.school.asset.service;

import com.school.asset.dto.DashboardChartsDto;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.HealthLevel;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.DamageReportRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final DateTimeFormatter MONTH_LABEL_FMT = DateTimeFormatter.ofPattern("MM/yyyy");

    private final AssetRepository assetRepository;
    private final LoanRepository loanRepository;
    private final DamageReportRepository damageReportRepository;

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public DashboardChartsDto buildChartData() {
        return new DashboardChartsDto(
                buildStatusSeries(),
                buildCategorySeries(),
                buildHealthLevelSeries(),
                buildMonthlyLoansSeries(),
                buildTopDamagedAssetsSeries(),
                buildTopLateBorrowers()
        );
    }

    private DashboardChartsDto.Series buildStatusSeries() {
        Map<AssetStatus, Long> counts = new EnumMap<>(AssetStatus.class);
        for (AssetStatus st : AssetStatus.values()) {
            counts.put(st, 0L);
        }
        for (Object[] row : assetRepository.countGroupByStatus()) {
            AssetStatus st = (AssetStatus) row[0];
            long c = ((Number) row[1]).longValue();
            counts.put(st, c);
        }

        Map<AssetStatus, String> palette = Map.of(
                AssetStatus.AVAILABLE, "#198754",
                AssetStatus.ON_LOAN, "#2563eb",
                AssetStatus.MAINTENANCE, "#f59e0b",
                AssetStatus.BROKEN, "#dc2626",
                AssetStatus.RETIRED, "#64748b"
        );

        List<String> labels = new ArrayList<>();
        List<Long> values = new ArrayList<>();
        List<String> colors = new ArrayList<>();
        for (AssetStatus st : AssetStatus.values()) {
            labels.add(st.getLabel());
            values.add(counts.getOrDefault(st, 0L));
            colors.add(palette.getOrDefault(st, "#64748b"));
        }
        return new DashboardChartsDto.Series(labels, values, colors);
    }

    private DashboardChartsDto.Series buildCategorySeries() {
        List<Object[]> rows = assetRepository.countGroupByCategory();
        List<String> labels = new ArrayList<>();
        List<Long> values = new ArrayList<>();
        List<String> colors = new ArrayList<>();
        for (Object[] row : rows) {
            labels.add(String.valueOf(row[0]));
            values.add(((Number) row[1]).longValue());
            colors.add("#3b82f6");
        }
        return new DashboardChartsDto.Series(labels, values, colors);
    }

    private DashboardChartsDto.Series buildHealthLevelSeries() {
        Map<HealthLevel, Long> counts = new EnumMap<>(HealthLevel.class);
        for (HealthLevel hl : HealthLevel.values()) {
            counts.put(hl, 0L);
        }
        for (Object[] row : assetRepository.countGroupByHealthLevel()) {
            HealthLevel hl = (HealthLevel) row[0];
            long c = ((Number) row[1]).longValue();
            counts.put(hl, c);
        }

        Map<HealthLevel, String> palette = Map.of(
                HealthLevel.GOOD, "#198754",
                HealthLevel.WATCH, "#0ea5e9",
                HealthLevel.NEEDS_MAINTENANCE, "#f59e0b",
                HealthLevel.RETIRE, "#dc2626"
        );

        List<String> labels = new ArrayList<>();
        List<Long> values = new ArrayList<>();
        List<String> colors = new ArrayList<>();
        for (HealthLevel hl : HealthLevel.values()) {
            labels.add(hl.getLabel());
            values.add(counts.getOrDefault(hl, 0L));
            colors.add(palette.getOrDefault(hl, "#64748b"));
        }
        return new DashboardChartsDto.Series(labels, values, colors);
    }

    private DashboardChartsDto.Series buildMonthlyLoansSeries() {
        LocalDate today = AppConstants.today();
        YearMonth currentMonth = YearMonth.from(today);
        YearMonth startMonth = currentMonth.minusMonths(11);
        LocalDateTime since = startMonth.atDay(1).atStartOfDay();

        Map<YearMonth, Long> countByMonth = new HashMap<>();
        for (Object[] row : loanRepository.countMonthlyLoansSince(since)) {
            int year = ((Number) row[0]).intValue();
            int month = ((Number) row[1]).intValue();
            long count = ((Number) row[2]).longValue();
            countByMonth.put(YearMonth.of(year, month), count);
        }

        List<String> labels = new ArrayList<>();
        List<Long> values = new ArrayList<>();
        List<String> colors = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            YearMonth ym = startMonth.plusMonths(i);
            labels.add(ym.format(MONTH_LABEL_FMT));
            values.add(countByMonth.getOrDefault(ym, 0L));
            colors.add("#2563eb");
        }
        return new DashboardChartsDto.Series(labels, values, colors);
    }

    private DashboardChartsDto.Series buildTopDamagedAssetsSeries() {
        List<Object[]> rows = damageReportRepository.findTopDamagedAssets(PageRequest.of(0, 7));
        List<String> labels = new ArrayList<>();
        List<Long> values = new ArrayList<>();
        List<String> colors = new ArrayList<>();

        for (Object[] row : rows) {
            String code = String.valueOf(row[1]);
            String name = String.valueOf(row[2]);
            long count = ((Number) row[3]).longValue();
            String shortName = name.length() > 26 ? name.substring(0, 25) + "…" : name;
            labels.add(code + " · " + shortName);
            values.add(count);
            colors.add("#ef4444");
        }
        return new DashboardChartsDto.Series(labels, values, colors);
    }

    private DashboardChartsDto.TopLateBorrowers buildTopLateBorrowers() {
        List<Object[]> rows = loanRepository.findTopLateBorrowers(PageRequest.of(0, 7));
        List<String> labels = new ArrayList<>();
        List<Long> lateCounts = new ArrayList<>();
        List<Long> totalLateDays = new ArrayList<>();

        for (Object[] row : rows) {
            String fullName = String.valueOf(row[1]);
            String dept = String.valueOf(row[2]);
            long count = ((Number) row[3]).longValue();
            long days = ((Number) row[4]).longValue();
            labels.add(dept.isEmpty() ? fullName : fullName + " (" + dept + ")");
            lateCounts.add(count);
            totalLateDays.add(days);
        }
        return new DashboardChartsDto.TopLateBorrowers(labels, lateCounts, totalLateDays);
    }
}
