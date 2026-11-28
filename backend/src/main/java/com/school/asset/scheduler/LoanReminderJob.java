// backend/src/main/java/com/school/asset/scheduler/LoanReminderJob.java
package com.school.asset.scheduler;

import com.school.asset.config.AppProperties;
import com.school.asset.entity.Loan;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.LoanStatus;
import com.school.asset.entity.enums.NotificationType;
import com.school.asset.entity.enums.Role;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.service.NotificationService;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Daily scheduled job (default 07:00 Asia/Ho_Chi_Minh) that:
 * 1. Sends due-soon reminders for ACTIVE loans due tomorrow (configurable).
 * 2. Transitions ACTIVE loans past due into OVERDUE and alerts borrower + MANAGERs.
 * 3. Sends repeat overdue reminders every 3 days (configurable) and escalates to ADMIN at 7+ days.
 * Duplicate notifications on the same day are suppressed via {@link NotificationService}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoanReminderJob {

    private final LoanRepository loanRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AppProperties appProperties;

    @Scheduled(cron = "${app.reminder.cron:0 0 7 * * *}", zone = AppConstants.TIMEZONE_ID)
    public void executeScheduled() {
        if (!appProperties.getReminder().isEnabled()) {
            log.debug("LoanReminderJob is disabled via app.reminder.enabled=false");
            return;
        }
        runDailyReminders(AppConstants.today());
    }

    /**
     * Runs the full reminder cycle for {@code today}. Exposed for manual triggering and unit tests.
     */
    public ReminderSummary runDailyReminders(LocalDate today) {
        int dueSoonDaysBefore = Math.max(1, appProperties.getReminder().getDueSoonDaysBefore());
        int repeatEveryDays = Math.max(1, appProperties.getReminder().getRepeatEveryDays());
        int adminEscalationDays = Math.max(1, appProperties.getReminder().getAdminEscalationDays());

        int dueSoonSent = 0;
        int newlyMarkedOverdue = 0;
        int repeatRemindersSent = 0;

        List<User> managers = userRepository.findByRoleAndEnabledTrue(Role.MANAGER);
        List<User> admins = userRepository.findByRoleAndEnabledTrue(Role.ADMIN);

        // 1. Due-soon reminders (ACTIVE loans due on today + dueSoonDaysBefore)
        LocalDate targetDueDate = today.plusDays(dueSoonDaysBefore);
        List<Loan> dueSoonLoans = loanRepository.findByStatusAndDueDate(LoanStatus.ACTIVE, targetDueDate);
        for (Loan loan : dueSoonLoans) {
            try {
                if (notificationService.sendDueSoonReminder(loan, today)) {
                    dueSoonSent++;
                }
            } catch (Exception ex) {
                log.error("Error processing due-soon reminder for loan {}: {}", loan.getId(), ex.getMessage(), ex);
            }
        }

        // 2. Newly overdue loans (ACTIVE loans with dueDate < today)
        Set<Long> handledToday = new HashSet<>();
        List<Loan> newlyOverdue = loanRepository.findByStatusAndDueDateBefore(LoanStatus.ACTIVE, today);
        for (Loan loan : newlyOverdue) {
            try {
                loan.setStatus(LoanStatus.OVERDUE);
                loanRepository.save(loan);
                newlyMarkedOverdue++;
                handledToday.add(loan.getId());

                long overdueDays = loan.overdueDaysAt(today);
                boolean escalateAdmin = overdueDays >= adminEscalationDays;
                notificationService.sendOverdueAlert(
                        loan, overdueDays, managers, admins, escalateAdmin, today, false);
            } catch (Exception ex) {
                log.error("Error marking loan {} overdue: {}", loan.getId(), ex.getMessage(), ex);
            }
        }

        // 3. Repeat reminders for already-OVERDUE loans (every repeatEveryDays; escalate to ADMIN at >= 7 days)
        List<Loan> existingOverdue = loanRepository.findByStatusOrderByDueDateAsc(LoanStatus.OVERDUE);
        for (Loan loan : existingOverdue) {
            if (handledToday.contains(loan.getId())) {
                continue;
            }
            try {
                long overdueDays = loan.overdueDaysAt(today);
                if (overdueDays <= 0) {
                    continue;
                }
                if (notificationService.alreadyNotifiedToday(
                        loan.getBorrower().getId(), loan.getId(), NotificationType.OVERDUE, today)) {
                    continue;
                }

                Optional<Long> daysSinceLast = notificationService.daysSinceLastNotification(
                        loan.getBorrower().getId(), loan.getId(), NotificationType.OVERDUE, today);
                boolean escalateAdmin = overdueDays >= adminEscalationDays;
                boolean hitEscalationMilestone = overdueDays == adminEscalationDays;
                boolean dueForRepeat = daysSinceLast.isEmpty() || daysSinceLast.get() >= repeatEveryDays;

                if (dueForRepeat || hitEscalationMilestone) {
                    if (notificationService.sendOverdueAlert(
                            loan, overdueDays, managers, admins, escalateAdmin, today, false)) {
                        repeatRemindersSent++;
                    }
                }
            } catch (Exception ex) {
                log.error("Error sending repeat overdue reminder for loan {}: {}", loan.getId(), ex.getMessage(), ex);
            }
        }

        ReminderSummary summary = new ReminderSummary(dueSoonSent, newlyMarkedOverdue, repeatRemindersSent);
        log.info("LoanReminderJob finished for {}: dueSoon={}, newlyOverdue={}, repeatOverdue={}",
                today, summary.dueSoonSent(), summary.newlyMarkedOverdue(), summary.repeatRemindersSent());
        return summary;
    }

    public record ReminderSummary(int dueSoonSent, int newlyMarkedOverdue, int repeatRemindersSent) {
    }
}
