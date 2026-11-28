// backend/src/main/java/com/school/asset/service/MaintenanceService.java
package com.school.asset.service;

import com.school.asset.dto.MaintenanceCompleteForm;
import com.school.asset.dto.MaintenanceCreateForm;
import com.school.asset.entity.Asset;
import com.school.asset.entity.DamageReport;
import com.school.asset.entity.MaintenanceRecord;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.DamageStatus;
import com.school.asset.entity.enums.MaintenanceStatus;
import com.school.asset.entity.enums.MaintenanceType;
import com.school.asset.entity.enums.NotificationType;
import com.school.asset.event.AssetHealthRecalculateEvent;
import com.school.asset.exception.BusinessException;
import com.school.asset.exception.ResourceNotFoundException;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.DamageReportRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.MaintenanceRecordRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.SecurityUtils;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
public class MaintenanceService {

    private static final List<DamageStatus> ACTIVE_DAMAGE_STATUSES =
            List.of(DamageStatus.OPEN, DamageStatus.IN_PROGRESS);

    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final AssetRepository assetRepository;
    private final DamageReportRepository damageReportRepository;
    private final LoanRepository loanRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public MaintenanceRecord createRecord(MaintenanceCreateForm form) {
        LocalDateTime now = AppConstants.now();
        Asset asset = assetRepository.findByIdForUpdate(form.getAssetId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thiết bị."));

        if (asset.getStatus() == AssetStatus.ON_LOAN || loanRepository.existsByAssetIdAndReturnedAtIsNull(asset.getId())) {
            throw new BusinessException("Thiết bị " + asset.getAssetCode()
                    + " đang được mượn. Vui lòng thu hồi trước khi đưa vào bảo trì/sửa chữa.");
        }

        User recorder = userRepository.findById(SecurityUtils.requireCurrentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người ghi nhận."));

        DamageReport linkedReport = null;
        if (form.getDamageReportId() != null) {
            linkedReport = damageReportRepository.findWithDetailsById(form.getDamageReportId()).orElse(null);
            if (linkedReport != null && !linkedReport.getAsset().getId().equals(asset.getId())) {
                linkedReport = null;
            }
        }
        if (linkedReport == null && form.getType() == MaintenanceType.REPAIR) {
            List<DamageReport> activeReports = damageReportRepository
                    .findByAssetIdAndStatusInOrderByCreatedAtDesc(asset.getId(), ACTIVE_DAMAGE_STATUSES);
            linkedReport = activeReports.stream()
                    .filter(dr -> dr.getStatus() == DamageStatus.OPEN)
                    .findFirst()
                    .orElse(activeReports.isEmpty() ? null : activeReports.get(0));
        }

        if (form.getType() == MaintenanceType.REPAIR
                && asset.getStatus() != AssetStatus.BROKEN
                && linkedReport == null) {
            throw new BusinessException("Chỉ được tạo phiếu Sửa chữa cho thiết bị đang báo hỏng hoặc ở trạng thái Hỏng. "
                    + "Với thiết bị đang hoạt động bình thường, vui lòng chọn Kiểm tra định kỳ hoặc Nâng cấp.");
        }

        MaintenanceRecord record = new MaintenanceRecord();
        record.setAsset(asset);
        record.setDamageReport(linkedReport);
        record.setType(form.getType());
        record.setDescription(form.getDescription().trim());
        record.setCost(form.getCost());
        record.setPerformedAt(form.getPerformedDate() != null
                ? form.getPerformedDate().atTime(8, 0)
                : now);
        record.setPerformedBy(StringUtils.hasText(form.getPerformedBy()) ? form.getPerformedBy().trim() : null);
        record.setRecordedBy(recorder);

        if (form.isCompleteImmediately()) {
            ConditionLevel resultCond = form.getResultCondition() != null
                    ? form.getResultCondition()
                    : ConditionLevel.GOOD;
            record.setStatus(MaintenanceStatus.COMPLETED);
            record.setCompletedAt(now);
            record.setResultCondition(resultCond);

            asset.setConditionLevel(resultCond);
            asset.setStatus(resultCond == ConditionLevel.DAMAGED ? AssetStatus.BROKEN : AssetStatus.AVAILABLE);

            if (linkedReport != null && linkedReport.isOpen()) {
                resolveDamageReport(linkedReport, recorder, now, "Đã xử lý qua phiếu " + form.getType().getLabel());
            }
        } else {
            record.setStatus(MaintenanceStatus.IN_PROGRESS);
            asset.setStatus(AssetStatus.MAINTENANCE);

            if (linkedReport != null && linkedReport.getStatus() == DamageStatus.OPEN) {
                linkedReport.setStatus(DamageStatus.IN_PROGRESS);
                linkedReport.setHandledBy(recorder);
                damageReportRepository.save(linkedReport);
            }
        }

        assetRepository.save(asset);
        MaintenanceRecord saved = maintenanceRecordRepository.save(record);

        auditLogService.log("CREATE_MAINTENANCE", "MAINTENANCE", saved.getId(),
                "Ghi nhận " + saved.getType().getLabel() + " cho " + asset.getAssetCode()
                        + " (" + saved.getStatus().getLabel() + ")");

        eventPublisher.publishEvent(new AssetHealthRecalculateEvent(asset.getId(), "MAINTENANCE_CREATED"));
        return saved;
    }

    @Transactional
    public MaintenanceRecord completeRecord(Long recordId, MaintenanceCompleteForm form) {
        LocalDateTime now = AppConstants.now();
        MaintenanceRecord record = maintenanceRecordRepository.findWithDetailsById(recordId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu bảo trì #" + recordId));

        if (record.isCompleted()) {
            throw new BusinessException("Phiếu bảo trì này đã hoàn thành trước đó.");
        }

        Asset asset = assetRepository.findByIdForUpdate(record.getAsset().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thiết bị."));
        User actor = userRepository.findById(SecurityUtils.requireCurrentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người thực hiện."));

        record.setStatus(MaintenanceStatus.COMPLETED);
        record.setCompletedAt(now);
        record.setResultCondition(form.getResultCondition());
        if (form.getCost() != null) {
            record.setCost(form.getCost());
        }
        if (StringUtils.hasText(form.getPerformedBy())) {
            record.setPerformedBy(form.getPerformedBy().trim());
        }
        if (StringUtils.hasText(form.getCompletionNote())) {
            record.setDescription(record.getDescription() + " | Kết quả: " + form.getCompletionNote().trim());
        }

        asset.setConditionLevel(form.getResultCondition());
        asset.setStatus(form.getResultCondition() == ConditionLevel.DAMAGED
                ? AssetStatus.BROKEN
                : AssetStatus.AVAILABLE);

        if (record.getDamageReport() != null && record.getDamageReport().isOpen()) {
            resolveDamageReport(record.getDamageReport(), actor, now,
                    StringUtils.hasText(form.getCompletionNote())
                            ? form.getCompletionNote().trim()
                            : "Đã hoàn thành sửa chữa, tình trạng: " + form.getResultCondition().getLabel());
        }

        assetRepository.save(asset);
        MaintenanceRecord saved = maintenanceRecordRepository.save(record);

        auditLogService.log("COMPLETE_MAINTENANCE", "MAINTENANCE", saved.getId(),
                "Hoàn tất bảo trì " + asset.getAssetCode()
                        + ", tình trạng mới: " + form.getResultCondition().getLabel()
                        + ", trạng thái: " + asset.getStatus().getLabel());

        eventPublisher.publishEvent(new AssetHealthRecalculateEvent(asset.getId(), "MAINTENANCE_COMPLETED"));
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<MaintenanceRecord> findRecords(MaintenanceStatus status, int page) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), AppConstants.DEFAULT_PAGE_SIZE);
        return status != null
                ? maintenanceRecordRepository.findByStatusOrderByPerformedAtDesc(status, pageable)
                : maintenanceRecordRepository.findAllByOrderByPerformedAtDesc(pageable);
    }

    @Transactional(readOnly = true)
    public BigDecimal sumCostLast12Months() {
        return maintenanceRecordRepository.sumCostSince(AppConstants.now().minusMonths(12));
    }

    @Transactional(readOnly = true)
    public long countInProgress() {
        return maintenanceRecordRepository.countByStatus(MaintenanceStatus.IN_PROGRESS);
    }

    @Transactional(readOnly = true)
    public List<Asset> findMaintainableAssets() {
        return assetRepository.findByDeletedFalseOrderByAssetCodeAsc().stream()
                .filter(a -> a.getStatus() != AssetStatus.ON_LOAN && a.getStatus() != AssetStatus.RETIRED)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, DamageReport> findActiveDamageReportsByAssetId() {
        List<DamageReport> activeReports = damageReportRepository
                .findByStatusInOrderByCreatedAtDesc(ACTIVE_DAMAGE_STATUSES);
        Map<Long, DamageReport> byAssetId = new LinkedHashMap<>();
        // Prefer OPEN reports over IN_PROGRESS when an asset has multiple open reports
        for (DamageReport dr : activeReports) {
            if (dr.getStatus() == DamageStatus.OPEN) {
                byAssetId.putIfAbsent(dr.getAsset().getId(), dr);
            }
        }
        for (DamageReport dr : activeReports) {
            byAssetId.putIfAbsent(dr.getAsset().getId(), dr);
        }
        return byAssetId;
    }

    @Transactional(readOnly = true)
    public List<Asset> findRepairableAssets() {
        Set<Long> reportedAssetIds = findActiveDamageReportsByAssetId().keySet();
        return findMaintainableAssets().stream()
                .filter(a -> a.getStatus() == AssetStatus.BROKEN || reportedAssetIds.contains(a.getId()))
                .toList();
    }

    private void resolveDamageReport(DamageReport report, User handler, LocalDateTime now, String note) {
        report.setStatus(DamageStatus.RESOLVED);
        report.setHandledBy(handler);
        report.setResolvedAt(now);
        report.setResolutionNote(note);
        damageReportRepository.save(report);

        notificationService.create(
                report.getReportedBy(),
                NotificationType.DAMAGE,
                "Đã sửa chữa xong " + report.getAsset().getAssetCode(),
                "Thiết bị \"" + report.getAsset().getName() + "\" đã hoàn tất sửa chữa: " + note,
                null,
                report.getAsset(),
                "/assets/" + report.getAsset().getId()
        );
    }
}
