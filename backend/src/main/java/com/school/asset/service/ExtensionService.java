// backend/src/main/java/com/school/asset/service/ExtensionService.java
package com.school.asset.service;

import com.school.asset.config.AppProperties;
import com.school.asset.entity.Loan;
import com.school.asset.entity.LoanExtensionRequest;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.ExtensionStatus;
import com.school.asset.entity.enums.LoanStatus;
import com.school.asset.entity.enums.NotificationType;
import com.school.asset.entity.enums.Role;
import com.school.asset.exception.AccessForbiddenException;
import com.school.asset.exception.BusinessException;
import com.school.asset.exception.ResourceNotFoundException;
import com.school.asset.repository.LoanExtensionRequestRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.CustomUserDetails;
import com.school.asset.security.SecurityUtils;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Manages teacher loan extension requests and manager approvals/rejections.
 * Rules: max 2 extensions per loan, max 7 days each, disallowed once overdue.
 */
@Service
@RequiredArgsConstructor
public class ExtensionService {

    private final LoanRepository loanRepository;
    private final LoanExtensionRequestRepository extensionRequestRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final AppProperties appProperties;

    @Transactional
    public LoanExtensionRequest submitExtensionRequest(Long loanId, int requestedDays, String reason) {
        LocalDate today = AppConstants.today();
        int maxExtensions = appProperties.getLoan().getMaxExtensions();
        int maxDays = appProperties.getLoan().getMaxExtensionDays();

        Loan loan = loanRepository.findWithDetailsById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu mượn #" + loanId));

        CustomUserDetails current = SecurityUtils.requireCurrentUser();
        if (!current.isManagerOrAdmin() && !loan.getBorrower().getId().equals(current.getId())) {
            throw new AccessForbiddenException("Bạn chỉ có thể gửi yêu cầu gia hạn cho phiếu mượn của chính mình.");
        }

        if (!loan.isOpen()) {
            throw new BusinessException("Phiếu mượn đã được trả, không thể gia hạn.");
        }
        if (loan.getStatus() == LoanStatus.OVERDUE || loan.getDueDate().isBefore(today)) {
            throw new BusinessException("Không thể gia hạn phiếu mượn đã quá hạn. Vui lòng hoàn trả thiết bị trước.");
        }
        if (loan.getExtendedCount() >= maxExtensions) {
            throw new BusinessException("Phiếu mượn đã đạt giới hạn tối đa " + maxExtensions + " lần gia hạn.");
        }
        if (requestedDays < 1 || requestedDays > maxDays) {
            throw new BusinessException("Số ngày gia hạn mỗi lần phải từ 1 đến " + maxDays + " ngày.");
        }
        if (extensionRequestRepository.existsByLoanIdAndStatus(loanId, ExtensionStatus.PENDING)) {
            throw new BusinessException("Phiếu mượn này đã có một yêu cầu gia hạn đang chờ duyệt.");
        }

        User requester = userRepository.findById(current.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người yêu cầu."));

        LoanExtensionRequest req = new LoanExtensionRequest();
        req.setLoan(loan);
        req.setRequestedBy(requester);
        req.setRequestedDays(requestedDays);
        req.setCurrentDueDate(loan.getDueDate());
        req.setRequestedDueDate(loan.getDueDate().plusDays(requestedDays));
        req.setReason(StringUtils.hasText(reason) ? reason.trim() : null);
        req.setStatus(ExtensionStatus.PENDING);

        LoanExtensionRequest saved = extensionRequestRepository.save(req);

        // Notify active managers
        List<User> managers = userRepository.findByRoleAndEnabledTrue(Role.MANAGER);
        for (User manager : managers) {
            notificationService.create(
                    manager,
                    NotificationType.EXTENSION,
                    "Yêu cầu gia hạn: " + loan.getAsset().getAssetCode(),
                    requester.getFullName() + " đề nghị gia hạn thêm " + requestedDays + " ngày (đến "
                            + saved.getRequestedDueDate().format(AppConstants.DATE_FORMATTER) + ").",
                    loan,
                    loan.getAsset(),
                    "/extensions"
            );
        }

        auditLogService.log("REQUEST_EXTENSION", "LOAN", loan.getId(),
                requester.getFullName() + " gửi yêu cầu gia hạn +" + requestedDays + " ngày cho "
                        + loan.getAsset().getAssetCode());
        return saved;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public LoanExtensionRequest approveRequest(Long requestId, String reviewNote) {
        LocalDate today = AppConstants.today();
        LocalDateTime now = AppConstants.now();
        int maxExtensions = appProperties.getLoan().getMaxExtensions();

        LoanExtensionRequest req = extensionRequestRepository.findWithDetailsById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu gia hạn #" + requestId));
        if (req.getStatus() != ExtensionStatus.PENDING) {
            throw new BusinessException("Yêu cầu gia hạn này đã được xử lý trước đó.");
        }

        Loan loan = loanRepository.findWithDetailsById(req.getLoan().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu mượn liên quan."));
        if (!loan.isOpen()) {
            throw new BusinessException("Thiết bị đã được trả, không thể duyệt gia hạn.");
        }
        if (loan.getStatus() == LoanStatus.OVERDUE || loan.getDueDate().isBefore(today)) {
            throw new BusinessException("Phiếu mượn đã quá hạn, không thể duyệt gia hạn. Hãy từ chối và yêu cầu trả thiết bị.");
        }
        if (loan.getExtendedCount() >= maxExtensions) {
            throw new BusinessException("Phiếu mượn đã vượt quá số lần gia hạn tối đa (" + maxExtensions + " lần).");
        }

        User reviewer = userRepository.findById(SecurityUtils.requireCurrentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người duyệt."));

        LocalDate newDueDate = loan.getDueDate().plusDays(req.getRequestedDays());
        loan.setDueDate(newDueDate);
        loan.setExtendedCount(loan.getExtendedCount() + 1);
        loanRepository.save(loan);

        req.setStatus(ExtensionStatus.APPROVED);
        req.setRequestedDueDate(newDueDate);
        req.setReviewedBy(reviewer);
        req.setReviewedAt(now);
        req.setReviewNote(StringUtils.hasText(reviewNote) ? reviewNote.trim() : null);
        LoanExtensionRequest saved = extensionRequestRepository.save(req);

        notificationService.create(
                loan.getBorrower(),
                NotificationType.EXTENSION,
                "Đã duyệt gia hạn " + loan.getAsset().getAssetCode(),
                "Yêu cầu gia hạn thêm " + req.getRequestedDays() + " ngày đã được duyệt. Hạn trả mới: "
                        + newDueDate.format(AppConstants.DATE_FORMATTER) + ".",
                loan,
                loan.getAsset(),
                "/my-loans"
        );

        auditLogService.log("APPROVE_EXTENSION", "LOAN", loan.getId(),
                "Duyệt gia hạn #" + saved.getId() + " cho " + loan.getAsset().getAssetCode()
                        + ", hạn trả mới " + newDueDate.format(AppConstants.DATE_FORMATTER));
        return saved;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public LoanExtensionRequest rejectRequest(Long requestId, String reviewNote) {
        LocalDateTime now = AppConstants.now();
        LoanExtensionRequest req = extensionRequestRepository.findWithDetailsById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu gia hạn #" + requestId));
        if (req.getStatus() != ExtensionStatus.PENDING) {
            throw new BusinessException("Yêu cầu gia hạn này đã được xử lý trước đó.");
        }

        User reviewer = userRepository.findById(SecurityUtils.requireCurrentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người duyệt."));

        req.setStatus(ExtensionStatus.REJECTED);
        req.setReviewedBy(reviewer);
        req.setReviewedAt(now);
        req.setReviewNote(StringUtils.hasText(reviewNote) ? reviewNote.trim() : "Không được chấp thuận");
        LoanExtensionRequest saved = extensionRequestRepository.save(req);

        Loan loan = req.getLoan();
        notificationService.create(
                loan.getBorrower(),
                NotificationType.EXTENSION,
                "Từ chối gia hạn " + loan.getAsset().getAssetCode(),
                "Yêu cầu gia hạn không được duyệt. Lý do: " + req.getReviewNote()
                        + ". Vui lòng trả thiết bị đúng hạn " + loan.getDueDate().format(AppConstants.DATE_FORMATTER) + ".",
                loan,
                loan.getAsset(),
                "/my-loans"
        );

        auditLogService.log("REJECT_EXTENSION", "LOAN", loan.getId(),
                "Từ chối gia hạn #" + saved.getId() + " cho " + loan.getAsset().getAssetCode()
                        + " (" + req.getReviewNote() + ")");
        return saved;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Page<LoanExtensionRequest> findRequests(ExtensionStatus status, int page) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), AppConstants.DEFAULT_PAGE_SIZE);
        return status != null
                ? extensionRequestRepository.findByStatusOrderByCreatedAtDesc(status, pageable)
                : extensionRequestRepository.findAllByOrderByCreatedAtDesc(pageable);
    }
}
