// backend/src/main/java/com/school/asset/controller/OverdueLoanController.java
package com.school.asset.controller;

import com.school.asset.config.AppProperties;
import com.school.asset.entity.Loan;
import com.school.asset.entity.enums.LoanStatus;
import com.school.asset.exception.BusinessException;
import com.school.asset.repository.LoanRepository;
import com.school.asset.scheduler.LoanReminderJob;
import com.school.asset.service.EmailService;
import com.school.asset.service.NotificationService;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/loans/overdue")
@RequiredArgsConstructor
public class OverdueLoanController {

    private final LoanRepository loanRepository;
    private final NotificationService notificationService;
    private final EmailService emailService;
    private final LoanReminderJob loanReminderJob;
    private final AppProperties appProperties;

    @GetMapping
    public String overduePage(Model model) {
        LocalDate today = AppConstants.today();
        int escalationDays = appProperties.getReminder().getAdminEscalationDays();

        List<Loan> overdueLoans = loanRepository.findAllOverdueLoans(LoanStatus.OVERDUE, today);
        long criticalCount = overdueLoans.stream()
                .filter(l -> l.overdueDaysAt(today) >= escalationDays)
                .count();
        long distinctBorrowers = overdueLoans.stream()
                .map(l -> l.getBorrower().getId())
                .distinct()
                .count();

        model.addAttribute("overdueLoans", overdueLoans);
        model.addAttribute("today", today);
        model.addAttribute("escalationDays", escalationDays);
        model.addAttribute("totalOverdue", overdueLoans.size());
        model.addAttribute("criticalCount", criticalCount);
        model.addAttribute("distinctBorrowers", distinctBorrowers);
        model.addAttribute("mailEnabled", emailService.isMailEnabled());
        model.addAttribute("repeatEveryDays", appProperties.getReminder().getRepeatEveryDays());
        return "loans/overdue";
    }

    @PostMapping("/{id}/remind")
    public String remindNow(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            String message = notificationService.sendManualOverdueReminder(id);
            redirectAttributes.addFlashAttribute("successMessage", message);
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/loans/overdue";
    }

    @PostMapping("/run-job")
    public String runReminderJobNow(RedirectAttributes redirectAttributes) {
        LoanReminderJob.ReminderSummary summary = loanReminderJob.runDailyReminders(AppConstants.today());
        redirectAttributes.addFlashAttribute("successMessage",
                "Đã chạy kiểm tra quá hạn: nhắc sắp đến hạn " + summary.dueSoonSent()
                        + ", chuyển quá hạn mới " + summary.newlyMarkedOverdue()
                        + ", nhắc lặp quá hạn " + summary.repeatRemindersSent() + ".");
        return "redirect:/loans/overdue";
    }
}
