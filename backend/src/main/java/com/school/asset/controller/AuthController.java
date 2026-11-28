// backend/src/main/java/com/school/asset/controller/AuthController.java
package com.school.asset.controller;

import com.school.asset.dto.ChangePasswordForm;
import com.school.asset.entity.User;
import com.school.asset.exception.BusinessException;
import com.school.asset.security.SecurityUtils;
import com.school.asset.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    @GetMapping("/")
    public String home() {
        return "redirect:/dashboard";
    }

    @GetMapping("/login")
    public String loginPage(@RequestParam(required = false) String error,
                            @RequestParam(required = false) String logout,
                            @RequestParam(required = false) String disabled,
                            @RequestParam(required = false) String locked,
                            @RequestParam(required = false) Long minutes,
                            @RequestParam(required = false) String expired,
                            Model model) {
        if (SecurityUtils.getCurrentUser().isPresent()) {
            return "redirect:/dashboard";
        }
        if (locked != null) {
            long wait = minutes != null && minutes > 0 ? minutes : 15;
            model.addAttribute("loginError",
                    "Tài khoản hoặc thiết bị tạm thời bị khóa do đăng nhập sai quá nhiều lần. Vui lòng thử lại sau "
                            + wait + " phút.");
        } else if (disabled != null) {
            model.addAttribute("loginError",
                    "Tài khoản của bạn đã bị khóa. Vui lòng liên hệ Ban giám hiệu.");
        } else if (error != null) {
            model.addAttribute("loginError", "Tên đăng nhập hoặc mật khẩu không đúng.");
        }
        if (logout != null) {
            model.addAttribute("loginInfo", "Bạn đã đăng xuất thành công.");
        } else if (expired != null) {
            model.addAttribute("loginInfo", "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
        }
        return "auth/login";
    }

    @GetMapping("/profile")
    public String profilePage(Model model) {
        User user = userService.getCurrentProfile();
        model.addAttribute("userProfile", user);
        if (!model.containsAttribute("passwordForm")) {
            model.addAttribute("passwordForm", new ChangePasswordForm());
        }
        return "auth/profile";
    }

    @PostMapping("/profile/password")
    public String changePassword(@Valid @ModelAttribute("passwordForm") ChangePasswordForm form,
                                 BindingResult bindingResult,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        if (form.getNewPassword() != null && !form.getNewPassword().equals(form.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "password.mismatch", "Mật khẩu xác nhận không khớp.");
        }
        if (bindingResult.hasErrors()) {
            model.addAttribute("userProfile", userService.getCurrentProfile());
            return "auth/profile";
        }
        try {
            userService.changeOwnPassword(form);
            redirectAttributes.addFlashAttribute("successMessage", "Đổi mật khẩu thành công.");
            return "redirect:/profile";
        } catch (BusinessException ex) {
            model.addAttribute("userProfile", userService.getCurrentProfile());
            model.addAttribute("errorMessage", ex.getMessage());
            return "auth/profile";
        }
    }
}
