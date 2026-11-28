// backend/src/main/java/com/school/asset/service/LoanService.java
package com.school.asset.service;

import com.school.asset.config.AppProperties;
import com.school.asset.dto.LoanIssueForm;
import com.school.asset.dto.LoanReturnForm;
import com.school.asset.dto.LoanReturnResult;
import com.school.asset.entity.Asset;
import com.school.asset.entity.DamageReport;
import com.school.asset.entity.Loan;
import com.school.asset.entity.LoanExtensionRequest;
import com.school.asset.entity.Notification;
import com.school.asset.entity.ProcurementRequest;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.DamageCause;
import com.school.asset.entity.enums.DamageSeverity;
import com.school.asset.entity.enums.DamageStatus;
import com.school.asset.entity.enums.DamagedReturnAction;
import com.school.asset.entity.enums.ExtensionStatus;
import com.school.asset.entity.enums.LoanStatus;
import com.school.asset.entity.enums.NotificationType;
import com.school.asset.entity.enums.ProcurementStatus;
import com.school.asset.entity.enums.ProcurementType;
import com.school.asset.entity.enums.Role;
import com.school.asset.event.AssetHealthRecalculateEvent;
import com.school.asset.exception.AccessForbiddenException;
import com.school.asset.exception.BusinessException;
import com.school.asset.exception.ResourceNotFoundException;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.DamageReportRepository;
import com.school.asset.repository.LoanExtensionRequestRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.NotificationRepository;
import com.school.asset.repository.ProcurementRequestRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.CustomUserDetails;
import com.school.asset.security.SecurityUtils;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoanService {

    private final AssetRepository assetRepository;
    private final LoanRepository loanRepository;
    private final UserRepository userRepository;
    private final DamageReportRepository damageReportRepository;
    private final ProcurementRequestRepository procurementRequestRepository;
    private final LoanExtensionRequestRepository extensionRequestRepository;
    private final NotificationRepository notificationRepository;
    private final FileStorageService fileStorageService;
    private final AuditLogService auditLogService;
    private final LoanSlipPdfService loanSlipPdfService;
    private final AppProperties appProperties;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Issues an AVAILABLE, loanable asset to a borrower inside a single transaction.
     * Protected against concurrent double-issuance by pessimistic asset lock, {@code @Version},
     * and the unique filtered index {@code ux_loans_open_asset}.
     */
    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Loan issueLoan(LoanIssueForm form) {
        LocalDate today = AppConstants.today();
        LocalDateTime now = AppConstants.now();

        validateDueDate(form.getDueDate(), today);

        // Lock asset row to serialize concurrent issuance attempts
        Asset asset = assetRepository.findByIdForUpdate(form.getAssetId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thiết bị cần cấp phát."));

        if (asset.getStatus() != AssetStatus.AVAILABLE) {
            throw new BusinessException("Thiết bị " + asset.getAssetCode()
                    + " hiện ở trạng thái \"" + asset.getStatus().getLabel() + "\", không thể cấp phát.");
        }
        if (asset.getCategory() == null || !asset.getCategory().isLoanable()) {
            throw new BusinessException("Loại thiết bị \""
                    + (asset.getCategory() != null ? asset.getCategory().getName() : "")
                    + "\" không thuộc danh mục cho mượn.");
        }
        if (loanRepository.existsByAssetIdAndReturnedAtIsNull(asset.getId())) {
            throw new BusinessException("Thiết bị " + asset.getAssetCode() + " hiện đang có phiếu mượn chưa trả.");
        }

        User borrower = userRepository.findWithDepartmentById(form.getBorrowerId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người nhận thiết bị."));
        if (!borrower.isEnabled()) {
            throw new BusinessException("Tài khoản người nhận \"" + borrower.getFullName() + "\" đang bị khóa.");
        }

        if (appProperties.getLoan().isBlockIfOverdue()
                && loanRepository.existsByBorrowerIdAndReturnedAtIsNullAndDueDateBefore(borrower.getId(), today)) {
            throw new BusinessException("Không thể cấp phát: " + borrower.getFullName()
                    + " đang có thiết bị quá hạn chưa trả. Vui lòng hoàn trả thiết bị quá hạn trước.");
        }

        Long issuerId = SecurityUtils.requireCurrentUser().getId();
        User issuer = userRepository.findById(issuerId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người cấp phát."));

        ConditionLevel issueCondition = form.getConditionOnIssue() != null
                ? form.getConditionOnIssue()
                : asset.getConditionLevel();

        Loan loan = new Loan();
        loan.setAsset(asset);
        loan.setBorrower(borrower);
        loan.setIssuedBy(issuer);
        loan.setIssuedAt(now);
        loan.setDueDate(form.getDueDate());
        loan.setStatus(LoanStatus.ACTIVE);
        loan.setConditionOnIssue(issueCondition);
        loan.setPurpose(trimToNull(form.getPurpose()));
        loan.setExtendedCount(0);

        asset.setStatus(AssetStatus.ON_LOAN);
        asset.setConditionLevel(issueCondition);

        assetRepository.save(asset);
        Loan savedLoan = loanRepository.save(loan);

        // In-app notification for borrower within the same transaction
        Notification notification = new Notification();
        notification.setUser(borrower);
        notification.setType(NotificationType.LOAN);
        notification.setTitle("Bạn đã được cấp phát thiết bị " + asset.getAssetCode());
        notification.setContent("Thiết bị: " + asset.getName()
                + ". Hạn trả dự kiến: " + savedLoan.getDueDate().format(AppConstants.DATE_FORMATTER) + ".");
        notification.setLoan(savedLoan);
        notification.setAsset(asset);
        notification.setLinkUrl("/my-loans");
        notificationRepository.save(notification);

        auditLogService.log("ISSUE_LOAN", "LOAN", savedLoan.getId(),
                "Cấp phát " + asset.getAssetCode() + " cho " + borrower.getFullName()
                        + ", hạn trả " + savedLoan.getDueDate().format(AppConstants.DATE_FORMATTER));

        return savedLoan;
    }

    /**
     * Receives a returned asset, records late days, executes the selected damaged-return workflow
     * if returned {@code DAMAGED}, and triggers health score recalculation.
     */
    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Loan returnLoan(Long loanId, LoanReturnForm form, MultipartFile returnImageFile) {
        return returnLoanWithOutcome(loanId, form, returnImageFile).loan();
    }

    /**
     * Receives a returned asset and returns the full outcome (linked damage report, optional disposal proposal,
     * and follow-up action) for post-return routing and feedback.
     */
    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public LoanReturnResult returnLoanWithOutcome(Long loanId, LoanReturnForm form, MultipartFile returnImageFile) {
        LocalDate today = AppConstants.today();
        LocalDateTime now = AppConstants.now();

        Loan loan = loanRepository.findWithDetailsById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu mượn #" + loanId));
        if (!loan.isOpen()) {
            throw new BusinessException("Phiếu mượn này đã được nhận trả trước đó.");
        }

        ConditionLevel returnCondition = form.getConditionOnReturn();
        boolean damaged = returnCondition == ConditionLevel.DAMAGED;
        String rawNote = trimToNull(form.getReturnNote());

        if (damaged && !StringUtils.hasText(rawNote)) {
            throw new BusinessException("Khi nhận trả thiết bị ở tình trạng Hư hỏng, vui lòng nhập mô tả chi tiết lỗi phát sinh.");
        }

        Asset asset = assetRepository.findByIdForUpdate(loan.getAsset().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thiết bị của phiếu mượn."));

        Long receiverId = SecurityUtils.requireCurrentUser().getId();
        User receiver = userRepository.findById(receiverId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người nhận trả."));

        String storedImageUrl = fileStorageService.storeImage(returnImageFile, "returns");
        int lateDays = (int) Math.max(0L, ChronoUnit.DAYS.between(loan.getDueDate(), today));

        DamageSeverity severity = form.getDamageSeverity() != null ? form.getDamageSeverity() : DamageSeverity.HIGH;
        DamageCause cause = form.getDamageCause() != null ? form.getDamageCause() : DamageCause.UNKNOWN;
        DamagedReturnAction action = damaged
                ? (form.getDamagedAction() != null ? form.getDamagedAction() : DamagedReturnAction.RECORD_ONLY)
                : null;

        String storedLoanNote = rawNote;
        if (damaged && rawNote != null && !rawNote.startsWith("[")) {
            String candidate = "[" + cause.getLabel() + "] " + rawNote;
            storedLoanNote = candidate.length() > 1000 ? candidate.substring(0, 1000) : candidate;
        }

        loan.setReturnedAt(now);
        loan.setReceivedBy(receiver);
        loan.setStatus(LoanStatus.RETURNED);
        loan.setConditionOnReturn(returnCondition);
        loan.setReturnNote(storedLoanNote);
        loan.setReturnImageUrl(storedImageUrl);
        loan.setLateDays(lateDays);

        asset.setConditionLevel(returnCondition);
        asset.setStatus(damaged ? AssetStatus.BROKEN : AssetStatus.AVAILABLE);

        assetRepository.save(asset);
        Loan savedLoan = loanRepository.save(loan);

        // Cancel any pending extension requests on this loan
        List<LoanExtensionRequest> extensions = extensionRequestRepository.findByLoanIdOrderByCreatedAtDesc(loanId);
        for (LoanExtensionRequest ext : extensions) {
            if (ext.getStatus() == ExtensionStatus.PENDING) {
                ext.setStatus(ExtensionStatus.CANCELLED);
                ext.setReviewedBy(receiver);
                ext.setReviewedAt(now);
                ext.setReviewNote("Tự động hủy do thiết bị đã được hoàn trả.");
                extensionRequestRepository.save(ext);
            }
        }

        DamageReport savedReport = null;
        ProcurementRequest disposalRequest = null;
        boolean notifiedAdmins = false;

        // Automatically open a damage report & run selected handling option when returned DAMAGED
        if (damaged) {
            DamageReport report = new DamageReport();
            report.setAsset(asset);
            report.setReportedBy(receiver);
            report.setLoan(savedLoan);
            String reportDesc = "Phát hiện hư hỏng khi nhận trả từ " + loan.getBorrower().getFullName()
                    + " (" + cause.getLabel() + "): " + rawNote;
            report.setDescription(reportDesc.length() > 1000 ? reportDesc.substring(0, 1000) : reportDesc);
            report.setImageUrl(storedImageUrl);
            report.setSeverity(severity);
            report.setStatus(DamageStatus.OPEN);
            report.setAiLabel(trimToNull(form.getAiLabel()));
            report.setAiConfidence(form.getAiConfidence());
            savedReport = damageReportRepository.save(report);

            auditLogService.log("AUTO_CREATE_DAMAGE_REPORT", "DAMAGE_REPORT", savedReport.getId(),
                    "Tự động tạo báo hỏng #" + savedReport.getId() + " cho " + asset.getAssetCode()
                            + " (Mức: " + severity.getLabel() + ", Nguyên nhân: " + cause.getLabel()
                            + ", Hướng xử lý: " + action.getLabel() + ")");

            if (action == DamagedReturnAction.PROPOSE_DISPOSAL) {
                ProcurementRequest req = new ProcurementRequest();
                req.setType(ProcurementType.DISPOSAL);
                String title = "Đề xuất thanh lý " + asset.getAssetCode() + " - " + asset.getName() + " (hỏng khi thu hồi)";
                req.setTitle(title.length() > 200 ? title.substring(0, 200) : title);
                req.setAsset(asset);
                req.setCategory(asset.getCategory());
                req.setQuantity(1);
                req.setEstimatedCost(asset.getPurchasePrice());
                String reason = "Thu hồi từ " + loan.getBorrower().getFullName()
                        + " ở tình trạng Hư hỏng (" + severity.getLabel() + " · " + cause.getLabel() + "): " + rawNote;
                req.setReason(reason.length() > 1000 ? reason.substring(0, 1000) : reason);
                req.setStatus(ProcurementStatus.PENDING);
                req.setRequestedBy(receiver);
                disposalRequest = procurementRequestRepository.save(req);

                auditLogService.log("AUTO_PROPOSE_DISPOSAL", "PROCUREMENT", disposalRequest.getId(),
                        "Tự động lập đề xuất thanh lý #" + disposalRequest.getId() + " cho " + asset.getAssetCode()
                                + " từ màn hình nhận trả hư hỏng");
            }

            // Escalate in-app alert to ADMIN (Ban giám hiệu) for severe / user-fault / disposal returns
            boolean shouldEscalate = severity == DamageSeverity.HIGH
                    || cause.isEscalateToAdmin()
                    || action == DamagedReturnAction.PROPOSE_DISPOSAL;
            if (shouldEscalate) {
                List<User> admins = userRepository.findByRoleAndEnabledTrue(Role.ADMIN);
                for (User admin : admins) {
                    if (admin.getId().equals(receiver.getId())) {
                        continue;
                    }
                    Notification adminNotif = new Notification();
                    adminNotif.setUser(admin);
                    adminNotif.setType(NotificationType.DAMAGE);
                    adminNotif.setTitle("Cảnh báo thu hồi thiết bị hư hỏng: " + asset.getAssetCode());
                    StringBuilder content = new StringBuilder();
                    content.append("Người mượn: ").append(loan.getBorrower().getFullName())
                            .append(" · Mức độ: ").append(severity.getLabel())
                            .append(" · Nguyên nhân: ").append(cause.getLabel())
                            .append(". Mô tả: ").append(rawNote);
                    if (disposalRequest != null) {
                        content.append(" (Đã lập đề xuất Thanh lý chờ BGH phê duyệt)");
                    }
                    String text = content.toString();
                    adminNotif.setContent(text.length() > 500 ? text.substring(0, 497) + "..." : text);
                    adminNotif.setLoan(savedLoan);
                    adminNotif.setAsset(asset);
                    adminNotif.setLinkUrl(disposalRequest != null ? "/recommendations" : "/loans/" + savedLoan.getId());
                    notificationRepository.save(adminNotif);
                    notifiedAdmins = true;
                }
            }
        }

        // Notify borrower of return confirmation
        Notification notification = new Notification();
        notification.setUser(loan.getBorrower());
        notification.setType(damaged ? NotificationType.DAMAGE : NotificationType.LOAN);
        notification.setTitle("Đã xác nhận trả thiết bị " + asset.getAssetCode());
        String lateText = lateDays > 0 ? " (trễ " + lateDays + " ngày)" : " (đúng hạn)";
        String borrowerContent = "Thiết bị " + asset.getName() + " đã được thu hồi" + lateText
                + ". Tình trạng lúc trả: " + returnCondition.getLabel()
                + (damaged ? " (" + severity.getLabel() + " - " + cause.getLabel() + ")." : ".");
        notification.setContent(borrowerContent);
        notification.setLoan(savedLoan);
        notification.setAsset(asset);
        notification.setLinkUrl("/my-loans");
        notificationRepository.save(notification);

        auditLogService.log("RETURN_LOAN", "LOAN", savedLoan.getId(),
                "Nhận trả " + asset.getAssetCode() + " từ " + loan.getBorrower().getFullName()
                        + ", tình trạng: " + returnCondition.getLabel()
                        + (lateDays > 0 ? ", trễ " + lateDays + " ngày" : ", đúng hạn"));

        // Trigger health score recalculation (handled by HealthScoreService)
        eventPublisher.publishEvent(new AssetHealthRecalculateEvent(asset.getId(), "LOAN_RETURNED"));

        return new LoanReturnResult(savedLoan, savedReport, disposalRequest, action, notifiedAdmins);
    }

    /**
     * Direct extension executed by MANAGER/ADMIN from the QR scan screen.
     * Enforces max 2 extensions per loan, max 7 days each, and disallows extending overdue loans.
     */
    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Loan extendLoanDirect(Long loanId, int days, String note) {
        LocalDate today = AppConstants.today();
        int maxExtensions = appProperties.getLoan().getMaxExtensions();
        int maxExtensionDays = appProperties.getLoan().getMaxExtensionDays();

        Loan loan = loanRepository.findWithDetailsById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu mượn #" + loanId));
        if (!loan.isOpen()) {
            throw new BusinessException("Phiếu mượn đã kết thúc, không thể gia hạn.");
        }
        if (loan.getStatus() == LoanStatus.OVERDUE || loan.getDueDate().isBefore(today)) {
            throw new BusinessException("Không thể gia hạn phiếu mượn đã quá hạn. Vui lòng hoàn trả thiết bị trước.");
        }
        if (loan.getExtendedCount() >= maxExtensions) {
            throw new BusinessException("Phiếu mượn đã đạt giới hạn tối đa " + maxExtensions + " lần gia hạn.");
        }
        if (days < 1 || days > maxExtensionDays) {
            throw new BusinessException("Số ngày gia hạn mỗi lần phải từ 1 đến " + maxExtensionDays + " ngày.");
        }

        LocalDate oldDueDate = loan.getDueDate();
        LocalDate newDueDate = oldDueDate.plusDays(days);
        loan.setDueDate(newDueDate);
        loan.setExtendedCount(loan.getExtendedCount() + 1);
        Loan saved = loanRepository.save(loan);

        Notification notification = new Notification();
        notification.setUser(loan.getBorrower());
        notification.setType(NotificationType.EXTENSION);
        notification.setTitle("Phiếu mượn " + loan.getAsset().getAssetCode() + " đã được gia hạn");
        notification.setContent("Hạn trả mới: " + newDueDate.format(AppConstants.DATE_FORMATTER)
                + " (gia hạn thêm " + days + " ngày, lần " + saved.getExtendedCount() + "/" + maxExtensions + ").");
        notification.setLoan(saved);
        notification.setAsset(loan.getAsset());
        notification.setLinkUrl("/my-loans");
        notificationRepository.save(notification);

        auditLogService.log("EXTEND_LOAN", "LOAN", saved.getId(),
                "Gia hạn trực tiếp " + loan.getAsset().getAssetCode() + " từ "
                        + oldDueDate.format(AppConstants.DATE_FORMATTER) + " sang "
                        + newDueDate.format(AppConstants.DATE_FORMATTER)
                        + (StringUtils.hasText(note) ? " (" + note.trim() + ")" : ""));

        return saved;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Page<Loan> searchLoans(String keyword, LoanStatus status, Long borrowerId, int page) {
        String normalized = StringUtils.hasText(keyword) ? keyword.trim() : null;
        return loanRepository.searchLoans(normalized, status, borrowerId,
                PageRequest.of(Math.max(0, page), AppConstants.DEFAULT_PAGE_SIZE,
                        Sort.by(Sort.Direction.DESC, "issuedAt")));
    }

    @Transactional(readOnly = true)
    public Loan getLoanDetails(Long loanId) {
        Loan loan = loanRepository.findWithDetailsById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu mượn #" + loanId));
        CustomUserDetails current = SecurityUtils.requireCurrentUser();
        if (!current.isManagerOrAdmin() && !loan.getBorrower().getId().equals(current.getId())) {
            throw new AccessForbiddenException("Bạn không có quyền xem phiếu mượn này.");
        }
        return loan;
    }

    @Transactional(readOnly = true)
    public Optional<Loan> findActiveLoanForAsset(Long assetId) {
        return loanRepository.findFirstByAssetIdAndReturnedAtIsNull(assetId);
    }

    @Transactional(readOnly = true)
    public List<Loan> findMyActiveLoans() {
        Long userId = SecurityUtils.requireCurrentUser().getId();
        return loanRepository.findByBorrowerIdAndReturnedAtIsNullOrderByDueDateAsc(userId);
    }

    @Transactional(readOnly = true)
    public Page<Loan> findMyLoanHistory(int page) {
        Long userId = SecurityUtils.requireCurrentUser().getId();
        return loanRepository.findByBorrowerIdOrderByIssuedAtDesc(
                userId, PageRequest.of(Math.max(0, page), AppConstants.DEFAULT_PAGE_SIZE));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public List<Asset> findIssuableAssets() {
        return assetRepository.findByDeletedFalseOrderByAssetCodeAsc().stream()
                .filter(Asset::isIssuable)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<DamageReport> findDamageReportForLoan(Long loanId) {
        return damageReportRepository.findFirstByLoanIdOrderByCreatedAtDesc(loanId);
    }

    @Transactional(readOnly = true)
    public byte[] generateLoanSlipPdf(Long loanId) {
        Loan loan = getLoanDetails(loanId);
        return loanSlipPdfService.generateLoanSlip(loan);
    }

    @Transactional(readOnly = true)
    public byte[] generateReturnReportPdf(Long loanId) {
        Loan loan = getLoanDetails(loanId);
        if (loan.isOpen()) {
            throw new BusinessException("Phiếu mượn chưa được nhận trả nên chưa thể xuất biên bản thu hồi.");
        }
        DamageReport damageReport = damageReportRepository.findFirstByLoanIdOrderByCreatedAtDesc(loanId).orElse(null);
        return loanSlipPdfService.generateReturnReport(loan, damageReport);
    }

    public boolean borrowerHasOverdueLoans(Long borrowerId) {
        return loanRepository.existsByBorrowerIdAndReturnedAtIsNullAndDueDateBefore(borrowerId, AppConstants.today());
    }

    private void validateDueDate(LocalDate dueDate, LocalDate today) {
        if (dueDate == null) {
            throw new BusinessException("Vui lòng chọn ngày trả dự kiến.");
        }
        if (dueDate.isBefore(today)) {
            throw new BusinessException("Ngày trả dự kiến không được ở quá khứ.");
        }
        int maxDays = appProperties.getLoan().getMaxLoanDays();
        if (dueDate.isAfter(today.plusDays(maxDays))) {
            throw new BusinessException("Ngày trả dự kiến không được vượt quá " + maxDays + " ngày kể từ hôm nay.");
        }
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
