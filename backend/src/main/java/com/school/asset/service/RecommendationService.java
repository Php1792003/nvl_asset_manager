// backend/src/main/java/com/school/asset/service/RecommendationService.java
package com.school.asset.service;

import com.school.asset.dto.RecommendationSummaryDto;
import com.school.asset.entity.Asset;
import com.school.asset.entity.Category;
import com.school.asset.entity.Loan;
import com.school.asset.entity.ProcurementRequest;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.HealthLevel;
import com.school.asset.entity.enums.MaintenanceType;
import com.school.asset.entity.enums.NotificationType;
import com.school.asset.entity.enums.ProcurementStatus;
import com.school.asset.entity.enums.ProcurementType;
import com.school.asset.entity.enums.RiskLevel;
import com.school.asset.entity.enums.Role;
import com.school.asset.exception.BusinessException;
import com.school.asset.exception.ResourceNotFoundException;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.CategoryRepository;
import com.school.asset.repository.DamageReportRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.MaintenanceRecordRepository;
import com.school.asset.repository.ProcurementRequestRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.SecurityUtils;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds AI-assisted maintenance & procurement recommendations grouped by category with cost estimates,
 * exports training CSV datasets for {@code ai-service/train.py}, and manages purchase/disposal approval workflows.
 */
@Service
@RequiredArgsConstructor
public class RecommendationService {

    private static final BigDecimal DEFAULT_REPLACEMENT_COST = BigDecimal.valueOf(8_000_000L);
    private static final BigDecimal MAINTENANCE_COST_RATIO = new BigDecimal("0.15");

    private final AssetRepository assetRepository;
    private final CategoryRepository categoryRepository;
    private final LoanRepository loanRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final DamageReportRepository damageReportRepository;
    private final ProcurementRequestRepository procurementRepository;
    private final UserRepository userRepository;
    private final AssetService assetService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public RecommendationSummaryDto buildRecommendations() {
        List<Asset> activeAssets = assetRepository
                .findByDeletedFalseAndStatusNotOrderByAssetCodeAsc(AssetStatus.RETIRED);

        List<Asset> atRisk = activeAssets.stream()
                .filter(this::isHighRiskOrAttention)
                .sorted(Comparator
                        .comparing((Asset a) -> a.getHealthScore() != null ? a.getHealthScore() : 100)
                        .thenComparing(a -> a.getFailureProbability() != null ? a.getFailureProbability() : BigDecimal.ZERO,
                                Comparator.reverseOrder()))
                .toList();

        Map<Long, CategoryAccumulator> groups = new LinkedHashMap<>();
        List<RecommendationSummaryDto.AssetRiskItem> assetItems = new ArrayList<>();

        int totalMaint = 0;
        int totalRetire = 0;
        BigDecimal grandMaintCost = BigDecimal.ZERO;
        BigDecimal grandReplaceCost = BigDecimal.ZERO;

        for (Asset asset : atRisk) {
            boolean recommendRetire = asset.getHealthLevel() == HealthLevel.RETIRE
                    || (asset.getStatus() == AssetStatus.BROKEN
                    && asset.getHealthScore() != null && asset.getHealthScore() < 45);

            BigDecimal replacementUnitCost = resolveReplacementCost(asset);
            BigDecimal estimatedCost;
            String actionLabel;

            Category cat = asset.getCategory();
            CategoryAccumulator acc = groups.computeIfAbsent(
                    cat.getId(), id -> new CategoryAccumulator(cat.getId(), cat.getName()));
            acc.totalAtRisk++;

            if (recommendRetire) {
                actionLabel = "Đề xuất thanh lý & mua thay thế";
                estimatedCost = replacementUnitCost;
                totalRetire++;
                grandReplaceCost = grandReplaceCost.add(estimatedCost);
                acc.retireCount++;
                acc.estimatedReplacementCost = acc.estimatedReplacementCost.add(estimatedCost);
            } else {
                actionLabel = "Đề xuất bảo trì / sửa chữa sớm";
                estimatedCost = replacementUnitCost.multiply(MAINTENANCE_COST_RATIO)
                        .setScale(-4, RoundingMode.HALF_UP)
                        .max(BigDecimal.valueOf(300_000L));
                totalMaint++;
                grandMaintCost = grandMaintCost.add(estimatedCost);
                acc.maintenanceCount++;
                acc.estimatedMaintenanceCost = acc.estimatedMaintenanceCost.add(estimatedCost);
            }

            assetItems.add(new RecommendationSummaryDto.AssetRiskItem(
                    asset,
                    actionLabel,
                    estimatedCost,
                    assetService.parseRiskFactors(asset.getRiskFactors())
            ));
        }

        List<RecommendationSummaryDto.CategoryGroup> categoryGroups = groups.values().stream()
                .map(CategoryAccumulator::toRecord)
                .sorted(Comparator.comparingInt(RecommendationSummaryDto.CategoryGroup::totalAtRisk).reversed())
                .toList();

        return new RecommendationSummaryDto(
                atRisk.size(),
                totalMaint,
                totalRetire,
                grandMaintCost,
                grandReplaceCost,
                categoryGroups,
                assetItems
        );
    }

    /**
     * Exports historical asset metrics as UTF-8 CSV compatible with {@code ai-service/train.py --csv}.
     */
    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public byte[] exportAiTrainingCsv() {
        LocalDate today = AppConstants.today();
        LocalDateTime now = AppConstants.now();
        List<Asset> assets = assetRepository.findByDeletedFalseOrderByAssetCodeAsc();

        StringBuilder sb = new StringBuilder();
        sb.append("age_years,lifespan_years,loan_count_90d,repair_count_12m,damage_reports_12m,")
                .append("last_condition,avg_loan_days,category,failed_within_30d\n");

        for (Asset asset : assets) {
            double ageYears = asset.ageInYears(today);
            int lifespan = asset.getCategory() != null && asset.getCategory().getDefaultLifespanYears() != null
                    ? asset.getCategory().getDefaultLifespanYears() : 5;
            long loans90d = loanRepository.countByAssetIdAndIssuedAtAfter(asset.getId(), now.minusDays(90));
            long repairs12m = maintenanceRecordRepository.countByAssetIdAndTypeAndPerformedAtAfter(
                    asset.getId(), MaintenanceType.REPAIR, now.minusMonths(12));
            long damages12m = damageReportRepository.countByAssetIdAndCreatedAtAfter(
                    asset.getId(), now.minusMonths(12));
            ConditionLevel cond = asset.getConditionLevel() != null ? asset.getConditionLevel() : ConditionLevel.GOOD;
            double avgDays = computeAvgLoanDays(asset);
            String category = asset.getCategory() != null ? asset.getCategory().getName() : "Khác";

            // Historical target label proxy: asset currently broken/maintenance or damaged/repaired in last 30 days
            boolean recentFailure = asset.getStatus() == AssetStatus.BROKEN
                    || asset.getStatus() == AssetStatus.MAINTENANCE
                    || damageReportRepository.countByAssetIdAndCreatedAtAfter(asset.getId(), now.minusDays(30)) > 0
                    || maintenanceRecordRepository.countByAssetIdAndTypeAndPerformedAtAfter(
                    asset.getId(), MaintenanceType.REPAIR, now.minusDays(30)) > 0;

            sb.append(String.format(Locale.US, "%.2f,%d,%d,%d,%d,%s,%.2f,%s,%d%n",
                    ageYears, lifespan, loans90d, repairs12m, damages12m,
                    cond.name(), avgDays, csvEscape(category), recentFailure ? 1 : 0));
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Page<ProcurementRequest> findProcurementRequests(ProcurementStatus status, int page) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), AppConstants.DEFAULT_PAGE_SIZE);
        return status != null
                ? procurementRepository.findByStatusOrderByCreatedAtDesc(status, pageable)
                : procurementRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ProcurementRequest createProcurementRequest(ProcurementType type,
                                                       String title,
                                                       Long assetId,
                                                       Long categoryId,
                                                       int quantity,
                                                       BigDecimal estimatedCost,
                                                       String reason) {
        if (!StringUtils.hasText(title)) {
            throw new BusinessException("Tiêu đề đề xuất không được để trống.");
        }
        if (quantity <= 0) {
            throw new BusinessException("Số lượng phải lớn hơn 0.");
        }

        User requester = userRepository.findById(SecurityUtils.requireCurrentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người đề xuất."));

        Asset asset = null;
        if (assetId != null) {
            asset = assetRepository.findByIdAndDeletedFalse(assetId)
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thiết bị liên quan."));
            if (type == ProcurementType.DISPOSAL
                    && procurementRepository.existsByAssetIdAndTypeAndStatus(assetId, ProcurementType.DISPOSAL, ProcurementStatus.PENDING)) {
                throw new BusinessException("Thiết bị " + asset.getAssetCode() + " đã có đề xuất thanh lý đang chờ duyệt.");
            }
        }

        Category category = null;
        if (categoryId != null) {
            category = categoryRepository.findById(categoryId).orElse(null);
        } else if (asset != null) {
            category = asset.getCategory();
        }

        ProcurementRequest req = new ProcurementRequest();
        req.setType(type);
        req.setTitle(title.trim());
        req.setAsset(asset);
        req.setCategory(category);
        req.setQuantity(quantity);
        req.setEstimatedCost(estimatedCost);
        req.setReason(StringUtils.hasText(reason) ? reason.trim() : null);
        req.setStatus(ProcurementStatus.PENDING);
        req.setRequestedBy(requester);

        ProcurementRequest saved = procurementRepository.save(req);

        for (User admin : userRepository.findByRoleAndEnabledTrue(Role.ADMIN)) {
            notificationService.create(
                    admin,
                    NotificationType.SYSTEM,
                    "Đề xuất " + type.getLabel().toLowerCase() + " chờ BGH duyệt",
                    requester.getFullName() + " gửi đề xuất: " + saved.getTitle(),
                    null,
                    asset,
                    "/recommendations"
            );
        }

        auditLogService.log("CREATE_PROCUREMENT", "PROCUREMENT", saved.getId(),
                "Tạo đề xuất " + type.getLabel() + ": " + saved.getTitle());
        return saved;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public ProcurementRequest approveProcurement(Long requestId, String reviewNote) {
        ProcurementRequest req = procurementRepository.findWithDetailsById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đề xuất #" + requestId));
        if (req.getStatus() != ProcurementStatus.PENDING) {
            throw new BusinessException("Đề xuất này đã được xử lý trước đó.");
        }

        User admin = userRepository.findById(SecurityUtils.requireCurrentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản Ban giám hiệu."));

        // If approving a DISPOSAL request linked to an asset, retire it if not on loan
        if (req.getType() == ProcurementType.DISPOSAL && req.getAsset() != null) {
            Asset asset = assetRepository.findByIdForUpdate(req.getAsset().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Thiết bị cần thanh lý không tồn tại."));
            if (asset.getStatus() == AssetStatus.ON_LOAN || loanRepository.existsByAssetIdAndReturnedAtIsNull(asset.getId())) {
                throw new BusinessException("Thiết bị " + asset.getAssetCode()
                        + " hiện đang được mượn. Vui lòng thu hồi trước khi duyệt thanh lý.");
            }
            asset.setStatus(AssetStatus.RETIRED);
            assetRepository.save(asset);
        }

        req.setStatus(ProcurementStatus.APPROVED);
        req.setReviewedBy(admin);
        req.setReviewedAt(AppConstants.now());
        req.setReviewNote(StringUtils.hasText(reviewNote) ? reviewNote.trim() : "Đã phê duyệt");
        ProcurementRequest saved = procurementRepository.save(req);

        notificationService.create(
                req.getRequestedBy(),
                NotificationType.SYSTEM,
                "Ban giám hiệu đã duyệt đề xuất #" + saved.getId(),
                "Đề xuất \"" + saved.getTitle() + "\" đã được phê duyệt.",
                null,
                saved.getAsset(),
                "/recommendations"
        );

        auditLogService.log("APPROVE_PROCUREMENT", "PROCUREMENT", saved.getId(),
                "BGH duyệt đề xuất " + saved.getType().getLabel() + ": " + saved.getTitle());
        return saved;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public ProcurementRequest rejectProcurement(Long requestId, String reviewNote) {
        ProcurementRequest req = procurementRepository.findWithDetailsById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đề xuất #" + requestId));
        if (req.getStatus() != ProcurementStatus.PENDING) {
            throw new BusinessException("Đề xuất này đã được xử lý trước đó.");
        }

        User admin = userRepository.findById(SecurityUtils.requireCurrentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản Ban giám hiệu."));

        req.setStatus(ProcurementStatus.REJECTED);
        req.setReviewedBy(admin);
        req.setReviewedAt(AppConstants.now());
        req.setReviewNote(StringUtils.hasText(reviewNote) ? reviewNote.trim() : "Không phê duyệt");
        ProcurementRequest saved = procurementRepository.save(req);

        notificationService.create(
                req.getRequestedBy(),
                NotificationType.SYSTEM,
                "Ban giám hiệu từ chối đề xuất #" + saved.getId(),
                "Đề xuất \"" + saved.getTitle() + "\" chưa được duyệt. Lý do: " + req.getReviewNote(),
                null,
                saved.getAsset(),
                "/recommendations"
        );

        auditLogService.log("REJECT_PROCUREMENT", "PROCUREMENT", saved.getId(),
                "BGH từ chối đề xuất " + saved.getType().getLabel() + ": " + saved.getTitle());
        return saved;
    }

    private boolean isHighRiskOrAttention(Asset a) {
        return a.getHealthLevel() == HealthLevel.NEEDS_MAINTENANCE
                || a.getHealthLevel() == HealthLevel.RETIRE
                || a.getRiskLevel() == RiskLevel.HIGH
                || a.getStatus() == AssetStatus.BROKEN;
    }

    private BigDecimal resolveReplacementCost(Asset asset) {
        if (asset.getCategory() != null && asset.getCategory().getEstimatedReplacementCost() != null
                && asset.getCategory().getEstimatedReplacementCost().signum() > 0) {
            return asset.getCategory().getEstimatedReplacementCost();
        }
        if (asset.getPurchasePrice() != null && asset.getPurchasePrice().signum() > 0) {
            return asset.getPurchasePrice();
        }
        return DEFAULT_REPLACEMENT_COST;
    }

    private double computeAvgLoanDays(Asset asset) {
        List<Loan> returned = loanRepository.findByAssetIdAndReturnedAtIsNotNull(asset.getId());
        if (returned.isEmpty()) {
            return asset.getCategory() != null && asset.getCategory().getDefaultLoanDays() != null
                    ? asset.getCategory().getDefaultLoanDays() : 7.0;
        }
        double sum = 0.0;
        for (Loan l : returned) {
            long hours = Math.max(1L, Duration.between(l.getIssuedAt(), l.getReturnedAt()).toHours());
            sum += hours / 24.0;
        }
        return sum / returned.size();
    }

    private String csvEscape(String value) {
        if (value == null) {
            return "\"\"";
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static final class CategoryAccumulator {
        private final Long categoryId;
        private final String categoryName;
        private int totalAtRisk;
        private int maintenanceCount;
        private int retireCount;
        private BigDecimal estimatedMaintenanceCost = BigDecimal.ZERO;
        private BigDecimal estimatedReplacementCost = BigDecimal.ZERO;

        private CategoryAccumulator(Long categoryId, String categoryName) {
            this.categoryId = categoryId;
            this.categoryName = categoryName;
        }

        private RecommendationSummaryDto.CategoryGroup toRecord() {
            return new RecommendationSummaryDto.CategoryGroup(
                    categoryId, categoryName, totalAtRisk, maintenanceCount, retireCount,
                    estimatedMaintenanceCost, estimatedReplacementCost);
        }
    }
}
