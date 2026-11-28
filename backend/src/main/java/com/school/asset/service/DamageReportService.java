// backend/src/main/java/com/school/asset/service/DamageReportService.java
package com.school.asset.service;

import com.school.asset.dto.DamageReportForm;
import com.school.asset.entity.Asset;
import com.school.asset.entity.DamageReport;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.DamageSeverity;
import com.school.asset.entity.enums.DamageStatus;
import com.school.asset.entity.enums.NotificationType;
import com.school.asset.entity.enums.Role;
import com.school.asset.event.AssetHealthRecalculateEvent;
import com.school.asset.exception.ResourceNotFoundException;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.DamageReportRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.CustomUserDetails;
import com.school.asset.security.SecurityUtils;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DamageReportService {

    private final DamageReportRepository damageReportRepository;
    private final AssetRepository assetRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public DamageReport createReport(DamageReportForm form, MultipartFile imageFile) {
        Asset asset = assetRepository.findByIdAndDeletedFalse(form.getAssetId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thiết bị cần báo hỏng."));

        User reporter = userRepository.findById(SecurityUtils.requireCurrentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người báo hỏng."));

        String imageUrl = fileStorageService.storeImage(imageFile, "damages");

        DamageReport report = new DamageReport();
        report.setAsset(asset);
        report.setReportedBy(reporter);
        report.setDescription(form.getDescription().trim());
        report.setSeverity(form.getSeverity());
        report.setStatus(DamageStatus.OPEN);
        report.setImageUrl(imageUrl);

        DamageReport saved = damageReportRepository.save(report);

        // If reported HIGH severity while sitting idle in storage, mark asset BROKEN to prevent accidental issuance
        if (form.getSeverity() == DamageSeverity.HIGH && asset.getStatus() == AssetStatus.AVAILABLE) {
            asset.setStatus(AssetStatus.BROKEN);
            assetRepository.save(asset);
        }

        // Notify active managers
        List<User> managers = userRepository.findByRoleAndEnabledTrue(Role.MANAGER);
        for (User manager : managers) {
            if (!manager.getId().equals(reporter.getId())) {
                notificationService.create(
                        manager,
                        NotificationType.DAMAGE,
                        "Báo hỏng (" + form.getSeverity().getLabel() + "): " + asset.getAssetCode(),
                        reporter.getFullName() + " báo hỏng \"" + asset.getName() + "\": " + report.getDescription(),
                        null,
                        asset,
                        "/damage-reports"
                );
            }
        }

        auditLogService.log("CREATE_DAMAGE_REPORT", "DAMAGE_REPORT", saved.getId(),
                "Báo hỏng " + asset.getAssetCode() + " (mức độ: " + form.getSeverity().getLabel() + ")");

        eventPublisher.publishEvent(new AssetHealthRecalculateEvent(asset.getId(), "DAMAGE_REPORTED"));
        return saved;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public DamageReport updateStatus(Long reportId, DamageStatus status, String resolutionNote) {
        DamageReport report = damageReportRepository.findWithDetailsById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu báo hỏng #" + reportId));

        User handler = userRepository.findById(SecurityUtils.requireCurrentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người xử lý."));

        report.setStatus(status);
        report.setHandledBy(handler);
        if (StringUtils.hasText(resolutionNote)) {
            report.setResolutionNote(resolutionNote.trim());
        }
        if (status == DamageStatus.RESOLVED) {
            report.setResolvedAt(AppConstants.now());
            notificationService.create(
                    report.getReportedBy(),
                    NotificationType.DAMAGE,
                    "Đã xử lý báo hỏng " + report.getAsset().getAssetCode(),
                    "Phiếu báo hỏng thiết bị \"" + report.getAsset().getName() + "\" đã được xử lý."
                            + (report.getResolutionNote() != null ? " Ghi chú: " + report.getResolutionNote() : ""),
                    null,
                    report.getAsset(),
                    "/assets/" + report.getAsset().getId()
            );
        }

        DamageReport saved = damageReportRepository.save(report);
        auditLogService.log("UPDATE_DAMAGE_REPORT", "DAMAGE_REPORT", saved.getId(),
                "Cập nhật báo hỏng #" + saved.getId() + " (" + report.getAsset().getAssetCode() + ") -> " + status.getLabel());
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<DamageReport> findReportsForCurrentUser(DamageStatus status, int page) {
        CustomUserDetails current = SecurityUtils.requireCurrentUser();
        PageRequest pageable = PageRequest.of(Math.max(0, page), AppConstants.DEFAULT_PAGE_SIZE);

        if (current.isManagerOrAdmin()) {
            return status != null
                    ? damageReportRepository.findByStatusOrderByCreatedAtDesc(status, pageable)
                    : damageReportRepository.findAllByOrderByCreatedAtDesc(pageable);
        }

        List<DamageReport> mine = damageReportRepository.findByReportedByIdOrderByCreatedAtDesc(current.getId());
        if (status != null) {
            mine = mine.stream().filter(r -> r.getStatus() == status).toList();
        }
        int start = Math.min((int) pageable.getOffset(), mine.size());
        int end = Math.min(start + pageable.getPageSize(), mine.size());
        return new PageImpl<>(mine.subList(start, end), pageable, mine.size());
    }

    @Transactional(readOnly = true)
    public DamageReport getById(Long id) {
        return damageReportRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu báo hỏng #" + id));
    }

    @Transactional(readOnly = true)
    public List<Asset> findAllActiveAssets() {
        return assetRepository.findByDeletedFalseOrderByAssetCodeAsc();
    }
}
