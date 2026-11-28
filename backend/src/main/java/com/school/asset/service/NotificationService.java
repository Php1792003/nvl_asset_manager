// backend/src/main/java/com/school/asset/service/NotificationService.java
package com.school.asset.service;

import com.school.asset.config.AppProperties;
import com.school.asset.entity.Asset;
import com.school.asset.entity.Loan;
import com.school.asset.entity.Notification;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.NotificationType;
import com.school.asset.entity.enums.Role;
import com.school.asset.exception.BusinessException;
import com.school.asset.exception.ResourceNotFoundException;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.NotificationRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.SecurityUtils;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Manages in-app notifications and coordinates asynchronous email alerts for due-soon and overdue loans.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final LoanRepository loanRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final AuditLogService auditLogService;
    private final AppProperties appProperties;

    @Transactional
    public Notification create(User recipient,
                               NotificationType type,
                               String title,
                               String content,
                               Loan loan,
                               Asset asset,
                               String linkUrl) {
        Notification n = new Notification();
        n.setUser(recipient);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setLoan(loan);
        n.setAsset(asset);
        n.setLinkUrl(linkUrl);
        n.setReadFlag(false);
        n.setSentEmail(false);
        return notificationRepository.save(n);
    }

    /**
     * Checks whether a notification of {@code type} was already sent today for this user and loan.
     */
    public boolean alreadyNotifiedToday(Long userId, Long loanId, NotificationType type, LocalDate today) {
        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = today.atTime(LocalTime.MAX);
        return notificationRepository.existsByUserIdAndLoanIdAndTypeAndCreatedAtBetween(
                userId, loanId, type, start, end);
    }

    /**
     * Returns days elapsed since the most recent notification of {@code type} for (userId, loanId),
     * or empty if never notified before.
     */
    public Optional<Long> daysSinceLastNotification(Long userId, Long loanId, NotificationType type, LocalDate today) {
        return notificationRepository.findFirstByUserIdAndLoanIdAndTypeOrderByCreatedAtDesc(userId, loanId, type)
                .map(n -> ChronoUnit.DAYS.between(n.getCreatedAt().toLocalDate(), today));
    }

    /**
     * Sends a due-soon reminder (in-app + async email) if not already sent today.
     *
     * @return {@code true} if a reminder was sent, {@code false} if skipped as duplicate.
     */
    @Transactional
    public boolean sendDueSoonReminder(Loan loan, LocalDate today) {
        User borrower = loan.getBorrower();
        if (alreadyNotifiedToday(borrower.getId(), loan.getId(), NotificationType.DUE_SOON, today)) {
            return false;
        }

        String dueStr = loan.getDueDate().format(AppConstants.DATE_FORMATTER);
        String title = "Thiết bị " + loan.getAsset().getAssetCode() + " sắp đến hạn trả";
        String content = "Thiết bị \"" + loan.getAsset().getName() + "\" đến hạn trả vào ngày " + dueStr
                + ". Vui lòng hoàn trả đúng hạn hoặc gửi yêu cầu gia hạn.";

        Notification saved = create(borrower, NotificationType.DUE_SOON, title, content,
                loan, loan.getAsset(), "/my-loans");

        String subject = "[Nhắc hạn trả] Thiết bị " + loan.getAsset().getAssetCode() + " đến hạn ngày " + dueStr;
        String recipientEmail = borrower.getEmail();
        String body = emailService.buildDueSoonEmailBody(loan);
        Long notifId = saved.getId();
        dispatchEmailAfterCommit(() -> emailService.sendHtmlEmailAsync(
                recipientEmail, Collections.emptyList(), subject, body, notifId));
        return true;
    }

    /**
     * Sends overdue alerts to borrower (with CC to MANAGERs, and to ADMINs when {@code escalateAdmin} is true).
     * Duplicate alerts on the same day are suppressed per recipient.
     *
     * @return {@code true} if borrower notification was sent.
     */
    @Transactional
    public boolean sendOverdueAlert(Loan loan,
                                    long overdueDays,
                                    List<User> managers,
                                    List<User> admins,
                                    boolean escalateAdmin,
                                    LocalDate today,
                                    boolean bypassSameDayCheck) {
        User borrower = loan.getBorrower();
        if (!bypassSameDayCheck && alreadyNotifiedToday(borrower.getId(), loan.getId(), NotificationType.OVERDUE, today)) {
            return false;
        }

        String dueStr = loan.getDueDate().format(AppConstants.DATE_FORMATTER);
        String title = "Quá hạn " + overdueDays + " ngày: " + loan.getAsset().getAssetCode();
        String content = "Thiết bị \"" + loan.getAsset().getName() + "\" đã quá hạn trả " + overdueDays
                + " ngày (hạn trả: " + dueStr + "). Vui lòng hoàn trả sớm cho Tổ Thiết bị.";

        Notification borrowerNotif = create(borrower, NotificationType.OVERDUE, title, content,
                loan, loan.getAsset(), "/my-loans");

        List<String> ccEmails = new ArrayList<>();
        String staffTitle = "Quá hạn " + overdueDays + " ngày - " + loan.getAsset().getAssetCode()
                + " (" + borrower.getFullName() + ")";
        String staffContent = borrower.getFullName() + " đang mượn \"" + loan.getAsset().getName()
                + "\" quá hạn " + overdueDays + " ngày (hạn trả: " + dueStr + ").";

        for (User manager : managers) {
            if (StringUtils.hasText(manager.getEmail())) {
                ccEmails.add(manager.getEmail());
            }
            if (!manager.getId().equals(borrower.getId())
                    && (bypassSameDayCheck || !alreadyNotifiedToday(manager.getId(), loan.getId(), NotificationType.OVERDUE, today))) {
                create(manager, NotificationType.OVERDUE, staffTitle, staffContent,
                        loan, loan.getAsset(), "/loans/overdue");
            }
        }

        if (escalateAdmin && admins != null) {
            for (User admin : admins) {
                if (StringUtils.hasText(admin.getEmail())) {
                    ccEmails.add(admin.getEmail());
                }
                if (!admin.getId().equals(borrower.getId())
                        && (bypassSameDayCheck || !alreadyNotifiedToday(admin.getId(), loan.getId(), NotificationType.OVERDUE, today))) {
                    create(admin, NotificationType.OVERDUE,
                            "[Cảnh báo BGH] " + staffTitle,
                            staffContent + " Thiết bị đã quá hạn từ " + appProperties.getReminder().getAdminEscalationDays() + " ngày trở lên.",
                            loan, loan.getAsset(), "/loans/overdue");
                }
            }
        }

        String subject = "[Quá hạn " + overdueDays + " ngày] Thiết bị " + loan.getAsset().getAssetCode()
                + " - " + borrower.getFullName();
        String recipientEmail = borrower.getEmail();
        String body = emailService.buildOverdueEmailBody(loan, overdueDays, escalateAdmin);
        Long notifId = borrowerNotif.getId();
        dispatchEmailAfterCommit(() -> emailService.sendHtmlEmailAsync(
                recipientEmail, ccEmails, subject, body, notifId));

        return true;
    }

    private void dispatchEmailAfterCommit(Runnable emailTask) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    emailTask.run();
                }
            });
        } else {
            emailTask.run();
        }
    }

    /**
     * Manual "Nhắc ngay" action invoked by MANAGER/ADMIN from the overdue loans page.
     */
    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public String sendManualOverdueReminder(Long loanId) {
        LocalDate today = AppConstants.today();
        Loan loan = loanRepository.findWithDetailsById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiếu mượn #" + loanId));
        if (!loan.isOpen()) {
            throw new BusinessException("Phiếu mượn này đã được hoàn trả.");
        }
        long overdueDays = loan.overdueDaysAt(today);
        if (overdueDays <= 0) {
            throw new BusinessException("Phiếu mượn này chưa quá hạn.");
        }

        int escalationDays = appProperties.getReminder().getAdminEscalationDays();
        boolean escalateAdmin = overdueDays >= escalationDays;
        List<User> managers = userRepository.findByRoleAndEnabledTrue(Role.MANAGER);
        List<User> admins = escalateAdmin ? userRepository.findByRoleAndEnabledTrue(Role.ADMIN) : Collections.emptyList();

        sendOverdueAlert(loan, overdueDays, managers, admins, escalateAdmin, today, true);

        auditLogService.log("MANUAL_OVERDUE_REMINDER", "LOAN", loan.getId(),
                "Gửi nhắc trả thủ công cho " + loan.getBorrower().getFullName()
                        + " - thiết bị " + loan.getAsset().getAssetCode() + " (quá hạn " + overdueDays + " ngày)");

        if (emailService.isMailEnabled() && StringUtils.hasText(loan.getBorrower().getEmail())) {
            return "Đã gửi thông báo trong hệ thống và xếp lịch gửi email nhắc trả tới "
                    + loan.getBorrower().getFullName() + " (" + loan.getBorrower().getEmail() + ").";
        }
        return "Đã gửi thông báo nhắc trả trong hệ thống tới " + loan.getBorrower().getFullName()
                + " (email SMTP hiện đang tắt hoặc người dùng chưa có email).";
    }

    @Transactional(readOnly = true)
    public Page<Notification> findMyNotifications(boolean unreadOnly, int page) {
        Long userId = SecurityUtils.requireCurrentUser().getId();
        PageRequest pageable = PageRequest.of(Math.max(0, page), AppConstants.DEFAULT_PAGE_SIZE);
        return unreadOnly
                ? notificationRepository.findByUserIdAndReadFlagFalseOrderByCreatedAtDesc(userId, pageable)
                : notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Transactional(readOnly = true)
    public long getMyUnreadCount() {
        Long userId = SecurityUtils.requireCurrentUser().getId();
        return notificationRepository.countByUserIdAndReadFlagFalse(userId);
    }

    @Transactional(readOnly = true)
    public List<Notification> getMyRecentNotifications() {
        Long userId = SecurityUtils.requireCurrentUser().getId();
        return notificationRepository.findTop10ByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional
    public void markAsRead(Long notificationId) {
        Long userId = SecurityUtils.requireCurrentUser().getId();
        Notification n = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông báo."));
        if (!n.isReadFlag()) {
            n.setReadFlag(true);
            n.setReadAt(AppConstants.now());
            notificationRepository.save(n);
        }
    }

    @Transactional
    public int markAllAsRead() {
        Long userId = SecurityUtils.requireCurrentUser().getId();
        return notificationRepository.markAllReadByUserId(userId, AppConstants.now());
    }
}
