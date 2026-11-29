// backend/src/main/java/com/school/asset/controller/GlobalModelAdvice.java
package com.school.asset.controller;

import com.school.asset.config.AppProperties;
import com.school.asset.entity.enums.ApprovalStatus;
import com.school.asset.entity.enums.ExtensionStatus;
import com.school.asset.repository.LoanExtensionRequestRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.NotificationRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.CustomUserDetails;
import com.school.asset.security.SecurityUtils;
import com.school.asset.util.AppConstants;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Collections;

/**
 * Injects shared UI context (current user, school name, navbar notifications, overdue badge)
 * into all Thymeleaf MVC views.
 */
@Slf4j
@ControllerAdvice
@RequiredArgsConstructor
public class GlobalModelAdvice {

    private final AppProperties appProperties;
    private final NotificationRepository notificationRepository;
    private final LoanRepository loanRepository;
    private final LoanExtensionRequestRepository extensionRequestRepository;
    private final UserRepository userRepository;

    @ModelAttribute
    public void populateCommonAttributes(HttpServletRequest request, Model model) {
        String uri = request.getRequestURI();
        if (shouldSkip(uri)) {
            return;
        }

        model.addAttribute("schoolName", appProperties.getSchoolName());
        model.addAttribute("currentPath", uri);

        CustomUserDetails user = SecurityUtils.getCurrentUser().orElse(null);
        model.addAttribute("currentUser", user);

        model.addAttribute("unreadNotificationCount", 0L);
        model.addAttribute("recentNotifications", Collections.emptyList());
        model.addAttribute("overdueCount", 0L);
        model.addAttribute("pendingExtensionCount", 0L);
        model.addAttribute("pendingApprovalUserCount", 0L);

        if (user == null || uri.startsWith("/error") || "/login".equals(uri) || uri.startsWith("/register")) {
            return;
        }

        try {
            model.addAttribute("unreadNotificationCount",
                    notificationRepository.countByUserIdAndReadFlagFalse(user.getId()));
            model.addAttribute("recentNotifications",
                    notificationRepository.findTop10ByUserIdOrderByCreatedAtDesc(user.getId()));

            if (user.isManagerOrAdmin()) {
                model.addAttribute("overdueCount",
                        loanRepository.countByReturnedAtIsNullAndDueDateBefore(AppConstants.today()));
                model.addAttribute("pendingExtensionCount",
                        extensionRequestRepository.countByStatus(ExtensionStatus.PENDING));
            }
            if (user.isAdmin()) {
                model.addAttribute("pendingApprovalUserCount",
                        userRepository.countByApprovalStatus(ApprovalStatus.PENDING_APPROVAL));
            }
        } catch (Exception ex) {
            log.warn("Could not load navbar counters for {}: {}", uri, ex.getMessage());
        }
    }

    private boolean shouldSkip(String uri) {
        if (uri == null) {
            return true;
        }
        return uri.startsWith("/api/")
                || uri.startsWith("/css/")
                || uri.startsWith("/js/")
                || uri.startsWith("/img/")
                || uri.startsWith("/uploads/")
                || uri.startsWith("/actuator/")
                || uri.endsWith("/qr.png");
    }
}
