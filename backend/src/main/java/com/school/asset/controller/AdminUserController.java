// backend/src/main/java/com/school/asset/controller/AdminUserController.java
package com.school.asset.controller;

import com.school.asset.dto.UserCreateForm;
import com.school.asset.dto.UserEditForm;
import com.school.asset.entity.AuditLog;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.ApprovalStatus;
import com.school.asset.entity.enums.Role;
import com.school.asset.exception.BusinessException;
import com.school.asset.service.AuditLogService;
import com.school.asset.service.UserService;
import com.school.asset.util.AppConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserService userService;
    private final AuditLogService auditLogService;

    @GetMapping("/users")
    public String listUsers(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) Role role,
                            @RequestParam(required = false) Boolean enabled,
                            @RequestParam(required = false) ApprovalStatus approvalStatus,
                            @RequestParam(defaultValue = "0") int page,
                            Model model) {
        int safePage = Math.max(0, page);
        PageRequest pageable = PageRequest.of(safePage, AppConstants.DEFAULT_PAGE_SIZE,
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<User> usersPage = userService.searchUsers(keyword, role, enabled, approvalStatus, pageable);

        model.addAttribute("usersPage", usersPage);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedRole", role);
        model.addAttribute("selectedEnabled", enabled);
        model.addAttribute("selectedApprovalStatus", approvalStatus);
        model.addAttribute("roles", Role.values());
        model.addAttribute("approvalStatuses", ApprovalStatus.values());
        model.addAttribute("pendingApprovalCount", userService.countPendingApprovals());
        return "admin/users/list";
    }

    @GetMapping("/users/new")
    public String newUserForm(Model model) {
        model.addAttribute("form", new UserCreateForm());
        model.addAttribute("roles", Role.values());
        model.addAttribute("departments", userService.findAllDepartments());
        model.addAttribute("isEdit", false);
        return "admin/users/form";
    }

    @PostMapping("/users/new")
    public String createUser(@Valid @ModelAttribute("form") UserCreateForm form,
                             BindingResult bindingResult,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        if (form.getPassword() != null && !form.getPassword().equals(form.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "password.mismatch", "Mật khẩu xác nhận không khớp.");
        }
        if (bindingResult.hasErrors()) {
            populateFormOptions(model, false);
            return "admin/users/form";
        }
        try {
            User created = userService.createUser(form);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã tạo tài khoản \"" + created.getUsername() + "\" thành công.");
            return "redirect:/admin/users";
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormOptions(model, false);
            return "admin/users/form";
        }
    }

    @GetMapping("/users/{id}/edit")
    public String editUserForm(@PathVariable Long id, Model model) {
        User user = userService.getById(id);
        model.addAttribute("form", UserEditForm.fromEntity(user));
        populateFormOptions(model, true);
        return "admin/users/form";
    }

    @PostMapping("/users/{id}/edit")
    public String updateUser(@PathVariable Long id,
                             @Valid @ModelAttribute("form") UserEditForm form,
                             BindingResult bindingResult,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            User existing = userService.getById(id);
            form.setId(existing.getId());
            form.setUsername(existing.getUsername());
            populateFormOptions(model, true);
            return "admin/users/form";
        }
        try {
            User updated = userService.updateUser(id, form);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã cập nhật thông tin tài khoản \"" + updated.getUsername() + "\".");
            return "redirect:/admin/users";
        } catch (BusinessException ex) {
            User existing = userService.getById(id);
            form.setId(existing.getId());
            form.setUsername(existing.getUsername());
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormOptions(model, true);
            return "admin/users/form";
        }
    }

    @PostMapping("/users/{id}/approve")
    public String approveUser(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            User approved = userService.approveUser(id);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã phê duyệt tài khoản \"" + approved.getFullName() + "\" (" + approved.getEmail()
                            + ") và gửi email thông báo kích hoạt.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/reject")
    public String rejectUser(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            User rejected = userService.rejectUser(id);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã từ chối yêu cầu đăng ký của \"" + rejected.getFullName() + "\" và gửi email thông báo.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/toggle")
    public String toggleUser(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            User updated = userService.toggleEnabled(id);
            redirectAttributes.addFlashAttribute("successMessage",
                    (updated.isEnabled() ? "Đã mở khóa" : "Đã khóa") + " tài khoản \"" + updated.getUsername() + "\".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @GetMapping("/audit-logs")
    public String auditLogs(@RequestParam(defaultValue = "0") int page, Model model) {
        int safePage = Math.max(0, page);
        Page<AuditLog> logsPage = auditLogService.findRecentLogs(
                PageRequest.of(safePage, AppConstants.DEFAULT_PAGE_SIZE));
        model.addAttribute("logsPage", logsPage);
        return "admin/audit-logs";
    }

    private void populateFormOptions(Model model, boolean isEdit) {
        model.addAttribute("roles", Role.values());
        model.addAttribute("departments", userService.findAllDepartments());
        model.addAttribute("isEdit", isEdit);
    }
}
