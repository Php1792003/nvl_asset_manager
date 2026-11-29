// backend/src/main/java/com/school/asset/service/UserService.java
package com.school.asset.service;

import com.school.asset.dto.ChangePasswordForm;
import com.school.asset.dto.RegisterForm;
import com.school.asset.dto.UserCreateForm;
import com.school.asset.dto.UserEditForm;
import com.school.asset.dto.UserOptionDto;
import com.school.asset.entity.Department;
import com.school.asset.entity.Notification;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.ApprovalStatus;
import com.school.asset.entity.enums.NotificationType;
import com.school.asset.entity.enums.Role;
import com.school.asset.exception.BusinessException;
import com.school.asset.exception.ResourceNotFoundException;
import com.school.asset.repository.DepartmentRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.NotificationRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.SecurityUtils;
import com.school.asset.util.AppConstants;
import com.school.asset.util.SchoolCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserService {

    public static final int OTP_EXPIRE_MINUTES = 15;
    public static final int OTP_RESEND_COOLDOWN_SECONDS = 60;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final LoanRepository loanRepository;
    private final NotificationRepository notificationRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final EmailService emailService;

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public Page<User> searchUsers(String keyword, Role role, Boolean enabled, ApprovalStatus approvalStatus, Pageable pageable) {
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        return userRepository.searchUsers(normalizedKeyword, role, enabled, approvalStatus, pageable);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public long countPendingApprovals() {
        return userRepository.countByApprovalStatus(ApprovalStatus.PENDING_APPROVAL);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public User getById(Long id) {
        return userRepository.findWithDepartmentById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng với ID " + id));
    }

    @Transactional(readOnly = true)
    public User getCurrentProfile() {
        Long userId = SecurityUtils.requireCurrentUser().getId();
        return userRepository.findWithDepartmentById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin tài khoản."));
    }

    @Transactional(readOnly = true)
    public List<Department> findAllDepartments() {
        return departmentRepository.findAllByOrderByNameAsc();
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public User createUser(UserCreateForm form) {
        String username = form.getUsername().trim().toLowerCase();
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new BusinessException("Tên đăng nhập '" + username + "' đã tồn tại.");
        }
        String email = normalizeNullable(form.getEmail());
        if (email != null && userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessException("Địa chỉ email '" + email + "' đã được sử dụng.");
        }
        if (!form.getPassword().equals(form.getConfirmPassword())) {
            throw new BusinessException("Mật khẩu xác nhận không khớp.");
        }

        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        user.setFullName(form.getFullName().trim());
        user.setEmail(email);
        user.setPhone(normalizeNullable(form.getPhone()));
        user.setDepartment(resolveDepartment(form.getDepartmentId()));
        user.setRole(form.getRole());
        user.setEnabled(form.isEnabled());
        user.setEmailVerified(true);
        user.setApprovalStatus(ApprovalStatus.APPROVED);

        User saved = userRepository.save(user);
        auditLogService.log("CREATE_USER", "USER", saved.getId(),
                "Tạo tài khoản " + saved.getUsername() + " (" + saved.getRole().getLabel() + ")");
        return saved;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public User updateUser(Long id, UserEditForm form) {
        User user = getById(id);
        Long currentUserId = SecurityUtils.getCurrentUserId();

        String email = normalizeNullable(form.getEmail());
        if (email != null && userRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new BusinessException("Địa chỉ email '" + email + "' đã được tài khoản khác sử dụng.");
        }

        if (StringUtils.hasText(form.getNewPassword()) && form.getNewPassword().length() < 6) {
            throw new BusinessException("Mật khẩu mới phải có ít nhất 6 ký tự.");
        }

        boolean wasActiveAdmin = user.getRole() == Role.ADMIN && user.isEnabled();
        boolean willBeActiveAdmin = form.getRole() == Role.ADMIN && form.isEnabled();
        if (wasActiveAdmin && !willBeActiveAdmin) {
            if (id.equals(currentUserId)) {
                throw new BusinessException("Bạn không thể tự khóa hoặc hạ quyền quản trị của chính mình.");
            }
            if (userRepository.countByRoleAndEnabledTrue(Role.ADMIN) <= 1) {
                throw new BusinessException("Hệ thống phải có ít nhất một tài khoản Ban giám hiệu (ADMIN) đang hoạt động.");
            }
        }

        user.setFullName(form.getFullName().trim());
        user.setEmail(email);
        user.setPhone(normalizeNullable(form.getPhone()));
        user.setDepartment(resolveDepartment(form.getDepartmentId()));
        user.setRole(form.getRole());
        user.setEnabled(form.isEnabled());

        StringBuilder detail = new StringBuilder("Cập nhật tài khoản ").append(user.getUsername())
                .append(" (vai trò: ").append(user.getRole().getLabel())
                .append(", trạng thái: ").append(user.isEnabled() ? "Hoạt động" : "Đã khóa").append(")");

        if (StringUtils.hasText(form.getNewPassword())) {
            user.setPasswordHash(passwordEncoder.encode(form.getNewPassword()));
            detail.append(" [Đặt lại mật khẩu]");
        }

        User saved = userRepository.save(user);
        auditLogService.log("UPDATE_USER", "USER", saved.getId(), detail.toString());
        return saved;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public User toggleEnabled(Long id) {
        User user = getById(id);
        Long currentUserId = SecurityUtils.getCurrentUserId();

        if (user.getApprovalStatus() != ApprovalStatus.APPROVED) {
            throw new BusinessException("Tài khoản chưa được phê duyệt. Vui lòng sử dụng thao tác Phê duyệt hoặc Từ chối.");
        }
        if (user.isEnabled() && id.equals(currentUserId)) {
            throw new BusinessException("Bạn không thể tự khóa tài khoản đang đăng nhập.");
        }
        if (user.isEnabled() && user.getRole() == Role.ADMIN
                && userRepository.countByRoleAndEnabledTrue(Role.ADMIN) <= 1) {
            throw new BusinessException("Không thể khóa tài khoản ADMIN duy nhất còn hoạt động.");
        }

        user.setEnabled(!user.isEnabled());
        User saved = userRepository.save(user);
        auditLogService.log(saved.isEnabled() ? "ENABLE_USER" : "DISABLE_USER", "USER", saved.getId(),
                (saved.isEnabled() ? "Mở khóa" : "Khóa") + " tài khoản " + saved.getUsername());
        return saved;
    }

    @Transactional
    public void changeOwnPassword(ChangePasswordForm form) {
        Long userId = SecurityUtils.requireCurrentUser().getId();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản."));

        if (!passwordEncoder.matches(form.getCurrentPassword(), user.getPasswordHash())) {
            throw new BusinessException("Mật khẩu hiện tại không chính xác.");
        }
        if (!form.getNewPassword().equals(form.getConfirmPassword())) {
            throw new BusinessException("Mật khẩu xác nhận không khớp.");
        }
        if (passwordEncoder.matches(form.getNewPassword(), user.getPasswordHash())) {
            throw new BusinessException("Mật khẩu mới không được trùng mật khẩu hiện tại.");
        }

        user.setPasswordHash(passwordEncoder.encode(form.getNewPassword()));
        userRepository.save(user);
        auditLogService.log("CHANGE_PASSWORD", "USER", user.getId(), "Người dùng tự đổi mật khẩu");
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public List<UserOptionDto> searchActiveBorrowers(String keyword) {
        String query = StringUtils.hasText(keyword) ? keyword.trim() : "";
        LocalDate today = AppConstants.today();
        List<User> users = userRepository.searchActiveUsers(query, PageRequest.of(0, 15));
        return users.stream()
                .map(u -> UserOptionDto.from(u,
                        loanRepository.existsByBorrowerIdAndReturnedAtIsNullAndDueDateBefore(u.getId(), today)))
                .toList();
    }

    @Transactional
    public User registerTeacher(RegisterForm form) {
        if (!form.isAgreePolicy()) {
            throw new BusinessException("Bạn cần đồng ý tuân thủ chính sách và điều khoản của hệ thống.");
        }
        String fullName = form.getFullName().trim();
        String username = form.getUsername().trim().toLowerCase();
        String campus = form.getCampus().trim();
        String teachingSubject = form.getTeachingSubject().trim();
        String email = form.getEmail().trim().toLowerCase();

        if (!SchoolCatalog.CAMPUSES.contains(campus)) {
            throw new BusinessException("Điểm trường được chọn không hợp lệ.");
        }
        if (!SchoolCatalog.THCS_SUBJECTS_2026_2027.contains(teachingSubject)) {
            throw new BusinessException("Môn giảng dạy được chọn không hợp lệ.");
        }
        if (!form.getPassword().equals(form.getConfirmPassword())) {
            throw new BusinessException("Mật khẩu xác nhận không khớp.");
        }

        Optional<User> existingOpt = userRepository.findByEmailIgnoreCase(email);
        User user;
        if (existingOpt.isPresent()) {
            User existing = existingOpt.get();
            if (existing.getApprovalStatus() == ApprovalStatus.APPROVED) {
                throw new BusinessException("Địa chỉ email '" + email + "' đã được đăng ký tài khoản trên hệ thống.");
            }
            if (existing.getApprovalStatus() == ApprovalStatus.PENDING_APPROVAL) {
                throw new BusinessException("Email '" + email + "' đã được xác nhận và đang chờ Ban Giám hiệu phê duyệt.");
            }
            // Ensure requested username is not owned by a different account
            Optional<User> byUsername = userRepository.findByUsernameIgnoreCase(username);
            if (byUsername.isPresent() && !byUsername.get().getId().equals(existing.getId())) {
                throw new BusinessException("Tên đăng nhập '" + username + "' đã tồn tại. Vui lòng chọn tên đăng nhập khác.");
            }
            // Allow re-registering cleanly if unverified (PENDING_EMAIL) or previously REJECTED
            user = existing;
            user.setUsername(username);
        } else {
            if (userRepository.existsByUsernameIgnoreCase(username)) {
                throw new BusinessException("Tên đăng nhập '" + username + "' đã tồn tại. Vui lòng chọn tên đăng nhập khác.");
            }
            user = new User();
            user.setUsername(username);
            user.setEmail(email);
            user.setRole(Role.TEACHER);
        }

        LocalDateTime now = AppConstants.now();
        String otpCode = generateOtpCode();

        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        user.setFullName(fullName);
        user.setCampus(campus);
        user.setTeachingSubject(teachingSubject);
        user.setDepartment(resolveDepartmentBySubject(teachingSubject));
        user.setRole(Role.TEACHER);
        user.setEnabled(false);
        user.setEmailVerified(false);
        user.setApprovalStatus(ApprovalStatus.PENDING_EMAIL);
        user.setEmailVerificationCode(otpCode);
        user.setEmailVerificationExpiresAt(now.plusMinutes(OTP_EXPIRE_MINUTES));
        user.setEmailVerificationSentAt(now);
        user.setApprovedBy(null);
        user.setApprovedAt(null);

        User saved = userRepository.save(user);

        auditLogService.log("REGISTER_USER", "USER", saved.getId(),
                "Giáo viên đăng ký tài khoản " + saved.getUsername() + " (" + email + ", "
                        + campus + ", môn " + teachingSubject + ") - chờ xác nhận mã OTP email");

        emailService.sendHtmlEmailAsync(
                saved.getEmail(),
                List.of(),
                "Mã xác nhận email đăng ký tài khoản - Trường THCS Nguyễn Văn Linh",
                emailService.buildEmailVerificationOtpBody(saved, otpCode, OTP_EXPIRE_MINUTES),
                null
        );

        return saved;
    }

    @Transactional
    public User verifyRegistrationEmail(String rawEmail, String rawCode) {
        if (!StringUtils.hasText(rawEmail) || !StringUtils.hasText(rawCode)) {
            throw new BusinessException("Vui lòng nhập đầy đủ địa chỉ email và mã xác nhận 6 chữ số.");
        }
        String email = rawEmail.trim().toLowerCase();
        String code = rawCode.trim();

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BusinessException("Không tìm thấy hồ sơ đăng ký với email '" + email + "'."));

        if (user.getApprovalStatus() == ApprovalStatus.APPROVED) {
            throw new BusinessException("Tài khoản này đã được phê duyệt. Bạn có thể đăng nhập ngay.");
        }
        if (user.isEmailVerified() && user.getApprovalStatus() == ApprovalStatus.PENDING_APPROVAL) {
            throw new BusinessException("Email đã được xác nhận trước đó. Tài khoản đang chờ Ban Giám hiệu phê duyệt.");
        }
        if (user.getApprovalStatus() != ApprovalStatus.PENDING_EMAIL) {
            throw new BusinessException("Trạng thái tài khoản không hợp lệ để xác nhận email.");
        }

        LocalDateTime now = AppConstants.now();
        if (user.getEmailVerificationCode() == null || !user.getEmailVerificationCode().equals(code)) {
            throw new BusinessException("Mã xác nhận không chính xác. Vui lòng kiểm tra lại hộp thư email.");
        }
        if (user.getEmailVerificationExpiresAt() == null || now.isAfter(user.getEmailVerificationExpiresAt())) {
            throw new BusinessException("Mã xác nhận đã hết hạn (quá " + OTP_EXPIRE_MINUTES + " phút). Vui lòng bấm \"Gửi lại mã xác nhận\".");
        }

        user.setEmailVerified(true);
        user.setEmailVerificationCode(null);
        user.setEmailVerificationExpiresAt(null);
        user.setApprovalStatus(ApprovalStatus.PENDING_APPROVAL);
        user.setEnabled(false);

        User saved = userRepository.save(user);

        auditLogService.log("VERIFY_EMAIL", "USER", saved.getId(),
                "Xác nhận email thành công cho " + saved.getEmail() + " - chuyển Ban Giám hiệu phê duyệt");

        // Notify all active ADMIN (Ban Giam hieu) accounts via bell notification & email
        List<User> admins = userRepository.findByRoleAndEnabledTrue(Role.ADMIN);
        for (User admin : admins) {
            Notification n = new Notification();
            n.setUser(admin);
            n.setType(NotificationType.SYSTEM);
            n.setTitle("Tài khoản giáo viên mới chờ phê duyệt: " + saved.getFullName());
            n.setContent(saved.getFullName() + " (" + saved.getEmail() + ", "
                    + (saved.getCampus() != null ? saved.getCampus() : "") + " - "
                    + (saved.getTeachingSubject() != null ? saved.getTeachingSubject() : "")
                    + ") đã xác nhận email và đang chờ Ban Giám hiệu phê duyệt.");
            n.setLinkUrl("/admin/users?approvalStatus=PENDING_APPROVAL");
            n.setReadFlag(false);
            n.setSentEmail(false);
            Notification savedAdminNotif = notificationRepository.save(n);

            if (StringUtils.hasText(admin.getEmail())) {
                emailService.sendHtmlEmailAsync(
                        admin.getEmail(),
                        List.of(),
                        "[Chờ phê duyệt] Tài khoản giáo viên mới - " + saved.getFullName(),
                        emailService.buildPendingApprovalAdminNoticeBody(saved),
                        savedAdminNotif.getId()
                );
            }
        }

        return saved;
    }

    @Transactional
    public void resendVerificationCode(String rawEmail) {
        if (!StringUtils.hasText(rawEmail)) {
            throw new BusinessException("Thiếu địa chỉ email để gửi lại mã xác nhận.");
        }
        String email = rawEmail.trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BusinessException("Không tìm thấy hồ sơ đăng ký với email '" + email + "'."));

        if (user.isEmailVerified() || user.getApprovalStatus() != ApprovalStatus.PENDING_EMAIL) {
            throw new BusinessException("Email này đã được xác nhận hoặc không ở trạng thái chờ xác nhận mã.");
        }

        LocalDateTime now = AppConstants.now();
        if (user.getEmailVerificationSentAt() != null) {
            long elapsed = Duration.between(user.getEmailVerificationSentAt(), now).getSeconds();
            if (elapsed >= 0 && elapsed < OTP_RESEND_COOLDOWN_SECONDS) {
                long wait = OTP_RESEND_COOLDOWN_SECONDS - elapsed;
                throw new BusinessException("Vui lòng đợi thêm " + wait + " giây trước khi yêu cầu gửi lại mã mới.");
            }
        }

        String newOtp = generateOtpCode();
        user.setEmailVerificationCode(newOtp);
        user.setEmailVerificationExpiresAt(now.plusMinutes(OTP_EXPIRE_MINUTES));
        user.setEmailVerificationSentAt(now);
        userRepository.save(user);

        emailService.sendHtmlEmailAsync(
                user.getEmail(),
                List.of(),
                "Mã xác nhận email mới - Trường THCS Nguyễn Văn Linh",
                emailService.buildEmailVerificationOtpBody(user, newOtp, OTP_EXPIRE_MINUTES),
                null
        );
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public User approveUser(Long id) {
        User user = getById(id);
        if (!user.isEmailVerified()) {
            throw new BusinessException("Tài khoản '" + user.getFullName() + "' chưa xác nhận địa chỉ email, chưa thể phê duyệt.");
        }
        if (user.getApprovalStatus() == ApprovalStatus.APPROVED && user.isEnabled()) {
            throw new BusinessException("Tài khoản này đã được phê duyệt và đang hoạt động.");
        }

        User approver = userRepository.findById(SecurityUtils.requireCurrentUser().getId()).orElse(null);
        user.setApprovalStatus(ApprovalStatus.APPROVED);
        user.setEnabled(true);
        user.setApprovedBy(approver);
        user.setApprovedAt(AppConstants.now());

        User saved = userRepository.save(user);

        Notification welcome = new Notification();
        welcome.setUser(saved);
        welcome.setType(NotificationType.SYSTEM);
        welcome.setTitle("Tài khoản của bạn đã được Ban Giám hiệu phê duyệt");
        welcome.setContent("Chào mừng " + saved.getFullName() + " đến với Hệ thống Quản lý Cơ sở vật chất. Tài khoản của bạn đã được kích hoạt đầy đủ.");
        welcome.setLinkUrl("/dashboard");
        welcome.setReadFlag(false);
        welcome.setSentEmail(false);
        Notification savedNotif = notificationRepository.save(welcome);

        auditLogService.log("APPROVE_USER", "USER", saved.getId(),
                "Ban Giám hiệu phê duyệt tài khoản " + saved.getUsername() + " (" + saved.getEmail() + ")");

        if (StringUtils.hasText(saved.getEmail())) {
            emailService.sendHtmlEmailAsync(
                    saved.getEmail(),
                    List.of(),
                    "Tài khoản đã được Ban Giám hiệu phê duyệt - Trường THCS Nguyễn Văn Linh",
                    emailService.buildAccountApprovedEmailBody(saved),
                    savedNotif.getId()
            );
        }

        return saved;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public User rejectUser(Long id) {
        User user = getById(id);
        if (user.getApprovalStatus() != ApprovalStatus.PENDING_APPROVAL) {
            throw new BusinessException("Chỉ có thể từ chối các tài khoản đang ở trạng thái Chờ BGH duyệt.");
        }

        User reviewer = userRepository.findById(SecurityUtils.requireCurrentUser().getId()).orElse(null);
        user.setApprovalStatus(ApprovalStatus.REJECTED);
        user.setEnabled(false);
        user.setApprovedBy(reviewer);
        user.setApprovedAt(AppConstants.now());

        User saved = userRepository.save(user);

        auditLogService.log("REJECT_USER", "USER", saved.getId(),
                "Ban Giám hiệu từ chối tài khoản đăng ký " + saved.getUsername() + " (" + saved.getEmail() + ")");

        if (StringUtils.hasText(saved.getEmail())) {
            emailService.sendHtmlEmailAsync(
                    saved.getEmail(),
                    List.of(),
                    "Thông báo về yêu cầu đăng ký tài khoản - Trường THCS Nguyễn Văn Linh",
                    emailService.buildAccountRejectedEmailBody(saved),
                    null
            );
        }

        return saved;
    }

    private String generateOtpCode() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
    }

    private Department resolveDepartmentBySubject(String subject) {
        String code = SchoolCatalog.resolveDepartmentCodeForSubject(subject);
        if (code == null) {
            return null;
        }
        return departmentRepository.findByCodeIgnoreCase(code).orElse(null);
    }

    private Department resolveDepartment(Long departmentId) {
        if (departmentId == null) {
            return null;
        }
        return departmentRepository.findById(departmentId)
                .orElseThrow(() -> new BusinessException("Tổ/Phòng ban được chọn không tồn tại."));
    }

    private String normalizeNullable(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
