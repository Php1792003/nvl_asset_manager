// backend/src/main/java/com/school/asset/controller/AuthController.java
package com.school.asset.controller;

import com.school.asset.dto.ChangePasswordForm;
import com.school.asset.dto.RegisterForm;
import com.school.asset.dto.VerifyEmailForm;
import com.school.asset.entity.User;
import com.school.asset.exception.BusinessException;
import com.school.asset.security.SecurityUtils;
import com.school.asset.service.UserService;
import com.school.asset.util.SchoolCatalog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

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
                            @RequestParam(required = false) String unverified,
                            @RequestParam(required = false) String email,
                            @RequestParam(required = false) String pendingApproval,
                            @RequestParam(required = false) String rejected,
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
        } else if (unverified != null) {
            model.addAttribute("loginWarning",
                    "Email đăng ký chưa được xác nhận. Vui lòng nhập mã xác nhận 6 chữ số đã gửi tới hộp thư của bạn.");
            if (StringUtils.hasText(email)) {
                model.addAttribute("unverifiedEmail", email.trim());
            }
        } else if (pendingApproval != null) {
            model.addAttribute("loginWarning",
                    "Email của bạn đã được xác nhận. Tài khoản hiện đang chờ Ban Giám hiệu nhà trường phê duyệt. Bạn sẽ nhận được email thông báo ngay khi được duyệt.");
        } else if (rejected != null) {
            model.addAttribute("loginError",
                    "Yêu cầu đăng ký tài khoản của bạn chưa được Ban Giám hiệu phê duyệt. Vui lòng liên hệ văn phòng nhà trường.");
        } else if (disabled != null) {
            model.addAttribute("loginError",
                    "Tài khoản của bạn đã bị khóa. Vui lòng liên hệ Ban giám hiệu.");
        } else if (error != null) {
            model.addAttribute("loginError", "Tên đăng nhập / email hoặc mật khẩu không đúng.");
        }
        if (logout != null) {
            model.addAttribute("loginInfo", "Bạn đã đăng xuất thành công.");
        } else if (expired != null) {
            model.addAttribute("loginInfo", "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
        }
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerPage(Model model) {
        if (SecurityUtils.getCurrentUser().isPresent()) {
            return "redirect:/dashboard";
        }
        if (!model.containsAttribute("registerForm")) {
            model.addAttribute("registerForm", new RegisterForm());
        }
        populateRegisterCatalogs(model);
        return "auth/register";
    }

    @PostMapping("/register")
    public String registerSubmit(@Valid @ModelAttribute("registerForm") RegisterForm form,
                                 BindingResult bindingResult,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        if (SecurityUtils.getCurrentUser().isPresent()) {
            return "redirect:/dashboard";
        }
        if (form.getPassword() != null && form.getConfirmPassword() != null
                && !form.getPassword().equals(form.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "password.mismatch", "Mật khẩu xác nhận không khớp.");
        }
        if (bindingResult.hasErrors()) {
            populateRegisterCatalogs(model);
            return "auth/register";
        }
        try {
            User created = userService.registerTeacher(form);
            redirectAttributes.addFlashAttribute("verifyInfo",
                    "Đã gửi mã xác nhận gồm 6 chữ số tới email " + created.getEmail()
                            + " (hiệu lực " + UserService.OTP_EXPIRE_MINUTES
                            + " phút). Vui lòng kiểm tra Hộp thư đến hoặc Thư rác và nhập mã bên dưới.");
            return "redirect:/register/verify?email=" + URLEncoder.encode(created.getEmail(), StandardCharsets.UTF_8);
        } catch (BusinessException ex) {
            model.addAttribute("registerError", ex.getMessage());
            populateRegisterCatalogs(model);
            return "auth/register";
        }
    }

    @GetMapping("/register/verify")
    public String verifyEmailPage(@RequestParam(required = false) String email, Model model) {
        if (SecurityUtils.getCurrentUser().isPresent()) {
            return "redirect:/dashboard";
        }
        if (!model.containsAttribute("verifyForm")) {
            VerifyEmailForm form = new VerifyEmailForm();
            if (StringUtils.hasText(email)) {
                form.setEmail(email.trim());
            }
            model.addAttribute("verifyForm", form);
        }
        model.addAttribute("otpExpireMinutes", UserService.OTP_EXPIRE_MINUTES);
        return "auth/verify-email";
    }

    @PostMapping("/register/verify")
    public String verifyEmailSubmit(@Valid @ModelAttribute("verifyForm") VerifyEmailForm form,
                                    BindingResult bindingResult,
                                    Model model,
                                    RedirectAttributes redirectAttributes) {
        if (SecurityUtils.getCurrentUser().isPresent()) {
            return "redirect:/dashboard";
        }
        if (bindingResult.hasErrors()) {
            model.addAttribute("otpExpireMinutes", UserService.OTP_EXPIRE_MINUTES);
            return "auth/verify-email";
        }
        try {
            User verified = userService.verifyRegistrationEmail(form.getEmail(), form.getCode());
            redirectAttributes.addFlashAttribute("loginSuccess",
                    "Xác nhận email " + verified.getEmail() + " thành công! "
                            + "Hồ sơ đăng ký của bạn đã được chuyển tới Ban Giám hiệu nhà trường phê duyệt. "
                            + "Khi được duyệt, hệ thống sẽ gửi email thông báo để bạn đăng nhập.");
            return "redirect:/login";
        } catch (BusinessException ex) {
            model.addAttribute("verifyError", ex.getMessage());
            model.addAttribute("otpExpireMinutes", UserService.OTP_EXPIRE_MINUTES);
            return "auth/verify-email";
        }
    }

    @PostMapping("/register/resend-code")
    public String resendVerificationCode(@RequestParam("email") String email,
                                         RedirectAttributes redirectAttributes) {
        if (SecurityUtils.getCurrentUser().isPresent()) {
            return "redirect:/dashboard";
        }
        try {
            userService.resendVerificationCode(email);
            redirectAttributes.addFlashAttribute("verifyInfo",
                    "Đã gửi lại mã xác nhận mới gồm 6 chữ số tới email " + email.trim()
                            + ". Vui lòng kiểm tra hộp thư của bạn.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("verifyError", ex.getMessage());
        }
        return "redirect:/register/verify?email=" + URLEncoder.encode(email != null ? email.trim() : "", StandardCharsets.UTF_8);
    }

    private void populateRegisterCatalogs(Model model) {
        model.addAttribute("campuses", SchoolCatalog.CAMPUSES);
        model.addAttribute("teachingSubjects", SchoolCatalog.THCS_SUBJECTS_2026_2027);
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
