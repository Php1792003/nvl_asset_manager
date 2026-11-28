// backend/src/main/java/com/school/asset/controller/NotificationController.java
package com.school.asset.controller;

import com.school.asset.entity.Notification;
import com.school.asset.service.NotificationService;
import com.school.asset.util.AppConstants;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;

@Controller
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping("/notifications")
    public String listNotifications(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                    @RequestParam(defaultValue = "0") int page,
                                    Model model) {
        Page<Notification> notificationsPage = notificationService.findMyNotifications(unreadOnly, page);
        model.addAttribute("notificationsPage", notificationsPage);
        model.addAttribute("unreadOnly", unreadOnly);
        return "notifications/list";
    }

    @PostMapping("/notifications/{id}/read")
    public Object markAsRead(@PathVariable Long id,
                             @RequestParam(required = false) String redirectTo,
                             HttpServletRequest request,
                             RedirectAttributes redirectAttributes) {
        notificationService.markAsRead(id);

        if ("XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))) {
            return ResponseEntity.ok(Map.of(
                    "status", "ok",
                    "unreadCount", notificationService.getMyUnreadCount()
            ));
        }

        if (redirectTo != null && redirectTo.startsWith("/") && !redirectTo.startsWith("//")) {
            return "redirect:" + redirectTo;
        }
        redirectAttributes.addFlashAttribute("successMessage", "Đã đánh dấu thông báo là đã đọc.");
        return "redirect:/notifications";
    }

    @PostMapping("/notifications/read-all")
    public String markAllAsRead(RedirectAttributes redirectAttributes) {
        int updated = notificationService.markAllAsRead();
        if (updated > 0) {
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã đánh dấu " + updated + " thông báo là đã đọc.");
        }
        return "redirect:/notifications";
    }

    @GetMapping("/api/notifications/summary")
    @ResponseBody
    public Map<String, Object> summary() {
        long unreadCount = notificationService.getMyUnreadCount();
        List<Map<String, Object>> items = notificationService.getMyRecentNotifications().stream()
                .map(n -> Map.<String, Object>of(
                        "id", n.getId(),
                        "type", n.getType().name(),
                        "title", n.getTitle(),
                        "content", n.getContent() != null ? n.getContent() : "",
                        "linkUrl", n.getLinkUrl() != null ? n.getLinkUrl() : "/notifications",
                        "read", n.isReadFlag(),
                        "createdAt", n.getCreatedAt().format(AppConstants.DATETIME_FORMATTER)
                ))
                .toList();
        return Map.of("unreadCount", unreadCount, "items", items);
    }
}
