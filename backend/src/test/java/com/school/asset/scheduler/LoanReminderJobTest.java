// backend/src/test/java/com/school/asset/scheduler/LoanReminderJobTest.java
package com.school.asset.scheduler;

import com.school.asset.config.AppProperties;
import com.school.asset.entity.Asset;
import com.school.asset.entity.Loan;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.LoanStatus;
import com.school.asset.entity.enums.NotificationType;
import com.school.asset.entity.enums.Role;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoanReminderJobTest {

    @Mock
    private LoanRepository loanRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;

    private LoanReminderJob job;
    private User manager;
    private User admin;
    private User teacher;

    @BeforeEach
    void setUp() {
        AppProperties appProperties = new AppProperties();
        job = new LoanReminderJob(loanRepository, userRepository, notificationService, appProperties);

        manager = createUser(1L, "manager", Role.MANAGER);
        admin = createUser(2L, "admin", Role.ADMIN);
        teacher = createUser(3L, "teacher", Role.TEACHER);

        when(userRepository.findByRoleAndEnabledTrue(Role.MANAGER)).thenReturn(List.of(manager));
        when(userRepository.findByRoleAndEnabledTrue(Role.ADMIN)).thenReturn(List.of(admin));
    }

    @Test
    @DisplayName("Sends due-soon reminders, flips newly overdue loans to OVERDUE, and obeys 3-day repeat & 7-day ADMIN escalation")
    void runDailyReminders_processesDueSoonNewlyOverdueAndRepeatEscalation() {
        LocalDate today = LocalDate.of(2026, 5, 10);

        Loan dueTomorrow = createLoan(10L, teacher, LoanStatus.ACTIVE, today.plusDays(1));
        Loan newlyOverdue = createLoan(20L, teacher, LoanStatus.ACTIVE, today.minusDays(2));
        Loan repeatDue = createLoan(30L, teacher, LoanStatus.OVERDUE, today.minusDays(4));
        Loan repeatTooRecent = createLoan(40L, teacher, LoanStatus.OVERDUE, today.minusDays(5));
        Loan adminEscalationLoan = createLoan(50L, teacher, LoanStatus.OVERDUE, today.minusDays(7));

        when(loanRepository.findByStatusAndDueDate(LoanStatus.ACTIVE, today.plusDays(1)))
                .thenReturn(List.of(dueTomorrow));
        when(loanRepository.findByStatusAndDueDateBefore(LoanStatus.ACTIVE, today))
                .thenReturn(List.of(newlyOverdue));
        when(loanRepository.findByStatusOrderByDueDateAsc(LoanStatus.OVERDUE))
                .thenReturn(List.of(repeatDue, repeatTooRecent, adminEscalationLoan));

        when(notificationService.sendDueSoonReminder(dueTomorrow, today)).thenReturn(true);

        // Repeat & escalation checks
        when(notificationService.alreadyNotifiedToday(teacher.getId(), 30L, NotificationType.OVERDUE, today))
                .thenReturn(false);
        when(notificationService.daysSinceLastNotification(teacher.getId(), 30L, NotificationType.OVERDUE, today))
                .thenReturn(Optional.of(3L));
        when(notificationService.sendOverdueAlert(eq(repeatDue), eq(4L), any(), any(), eq(false), eq(today), eq(false)))
                .thenReturn(true);

        when(notificationService.alreadyNotifiedToday(teacher.getId(), 40L, NotificationType.OVERDUE, today))
                .thenReturn(false);
        when(notificationService.daysSinceLastNotification(teacher.getId(), 40L, NotificationType.OVERDUE, today))
                .thenReturn(Optional.of(1L));

        when(notificationService.alreadyNotifiedToday(teacher.getId(), 50L, NotificationType.OVERDUE, today))
                .thenReturn(false);
        when(notificationService.daysSinceLastNotification(teacher.getId(), 50L, NotificationType.OVERDUE, today))
                .thenReturn(Optional.of(2L));
        when(notificationService.sendOverdueAlert(eq(adminEscalationLoan), eq(7L), any(), any(), eq(true), eq(today), eq(false)))
                .thenReturn(true);

        LoanReminderJob.ReminderSummary summary = job.runDailyReminders(today);

        assertThat(summary.dueSoonSent()).isEqualTo(1);
        assertThat(summary.newlyMarkedOverdue()).isEqualTo(1);
        assertThat(summary.repeatRemindersSent()).isEqualTo(2);

        // Newly overdue loan transitioned to OVERDUE and persisted
        assertThat(newlyOverdue.getStatus()).isEqualTo(LoanStatus.OVERDUE);
        verify(loanRepository).save(newlyOverdue);
        verify(notificationService).sendOverdueAlert(
                newlyOverdue, 2L, List.of(manager), List.of(admin), false, today, false);

        // Loan notified 1 day ago (not yet 3 days and not at 7-day milestone) must NOT be notified
        verify(notificationService, never()).sendOverdueAlert(
                eq(repeatTooRecent), eq(5L), any(), any(), eq(false), eq(today), eq(false));

        // Loan hitting 7-day milestone escalates to ADMIN even if last notified 2 days ago
        verify(notificationService).sendOverdueAlert(
                adminEscalationLoan, 7L, List.of(manager), List.of(admin), true, today, false);
    }

    @Test
    @DisplayName("Skips duplicate notifications when borrower was already notified today")
    void runDailyReminders_whenAlreadyNotifiedToday_skipsDuplicate() {
        LocalDate today = LocalDate.of(2026, 5, 10);
        Loan existingOverdue = createLoan(60L, teacher, LoanStatus.OVERDUE, today.minusDays(9));

        when(loanRepository.findByStatusAndDueDate(LoanStatus.ACTIVE, today.plusDays(1))).thenReturn(List.of());
        when(loanRepository.findByStatusAndDueDateBefore(LoanStatus.ACTIVE, today)).thenReturn(List.of());
        when(loanRepository.findByStatusOrderByDueDateAsc(LoanStatus.OVERDUE)).thenReturn(List.of(existingOverdue));
        when(notificationService.alreadyNotifiedToday(teacher.getId(), 60L, NotificationType.OVERDUE, today))
                .thenReturn(true);

        LoanReminderJob.ReminderSummary summary = job.runDailyReminders(today);

        assertThat(summary.repeatRemindersSent()).isZero();
        verify(notificationService, never()).sendOverdueAlert(
                eq(existingOverdue), eq(9L), any(), any(), eq(true), eq(today), eq(false));
    }

    private User createUser(Long id, String username, Role role) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setFullName(username);
        u.setEmail(username + "@school.edu.vn");
        u.setRole(role);
        u.setEnabled(true);
        return u;
    }

    private Loan createLoan(Long id, User borrower, LoanStatus status, LocalDate dueDate) {
        Asset asset = new Asset();
        asset.setId(id);
        asset.setAssetCode("TB-2026-000" + id);
        asset.setName("Thiết bị #" + id);

        Loan loan = new Loan();
        loan.setId(id);
        loan.setAsset(asset);
        loan.setBorrower(borrower);
        loan.setIssuedBy(manager);
        loan.setDueDate(dueDate);
        loan.setStatus(status);
        return loan;
    }
}
