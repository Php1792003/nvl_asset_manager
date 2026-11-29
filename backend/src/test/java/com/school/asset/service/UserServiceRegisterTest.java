// backend/src/test/java/com/school/asset/service/UserServiceRegisterTest.java
package com.school.asset.service;

import com.school.asset.dto.RegisterForm;
import com.school.asset.entity.Department;
import com.school.asset.entity.Notification;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.ApprovalStatus;
import com.school.asset.entity.enums.Role;
import com.school.asset.exception.BusinessException;
import com.school.asset.repository.DepartmentRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.NotificationRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.CustomUserDetails;
import com.school.asset.util.AppConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceRegisterTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private DepartmentRepository departmentRepository;
    @Mock
    private LoanRepository loanRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuditLogService auditLogService;
    @Mock
    private EmailService emailService;

    @InjectMocks
    private UserService userService;

    private RegisterForm validForm;

    @BeforeEach
    void setUp() {
        validForm = new RegisterForm();
        validForm.setFullName("Nguyễn Văn Minh");
        validForm.setUsername("gv.minh");
        validForm.setCampus("Phân hiệu 1");
        validForm.setEmail("minh.nv@gmail.com");
        validForm.setTeachingSubject("Khoa học tự nhiên (Vật lí - Hóa học - Sinh học)");
        validForm.setPassword("Secret@123");
        validForm.setConfirmPassword("Secret@123");
        validForm.setAgreePolicy(true);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void registerTeacher_createsDisabledPendingEmailUserAndSendsOtp() {
        Department khtn = new Department();
        khtn.setId(4L);
        khtn.setCode("KHTN");
        khtn.setName("Tổ Khoa học Tự nhiên");

        when(userRepository.findByEmailIgnoreCase("minh.nv@gmail.com")).thenReturn(Optional.empty());
        when(userRepository.existsByUsernameIgnoreCase("gv.minh")).thenReturn(false);
        when(departmentRepository.findByCodeIgnoreCase("KHTN")).thenReturn(Optional.of(khtn));
        when(passwordEncoder.encode("Secret@123")).thenReturn("$2a$10$encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(99L);
            return u;
        });
        when(emailService.buildEmailVerificationOtpBody(any(User.class), anyString(), eq(15))).thenReturn("<p>OTP</p>");

        User created = userService.registerTeacher(validForm);

        assertEquals(99L, created.getId());
        assertEquals("gv.minh", created.getUsername());
        assertEquals(Role.TEACHER, created.getRole());
        assertFalse(created.isEnabled(), "New self-registered user must stay disabled until verified & approved");
        assertFalse(created.isEmailVerified());
        assertEquals(ApprovalStatus.PENDING_EMAIL, created.getApprovalStatus());
        assertNotNull(created.getEmailVerificationCode());
        assertTrue(created.getEmailVerificationCode().matches("^\\d{6}$"));
        assertNotNull(created.getEmailVerificationExpiresAt());
        assertSame(khtn, created.getDepartment());

        verify(emailService).sendHtmlEmailAsync(eq("minh.nv@gmail.com"), anyList(), contains("Mã xác nhận"), eq("<p>OTP</p>"), isNull());
    }

    @Test
    void verifyRegistrationEmail_validOtp_movesToPendingApprovalAndNotifiesAdmins() {
        User pending = new User();
        pending.setId(99L);
        pending.setUsername("minh.nv");
        pending.setFullName("Nguyễn Văn Minh");
        pending.setEmail("minh.nv@gmail.com");
        pending.setCampus("Phân hiệu 1");
        pending.setTeachingSubject("Toán");
        pending.setRole(Role.TEACHER);
        pending.setEnabled(false);
        pending.setEmailVerified(false);
        pending.setApprovalStatus(ApprovalStatus.PENDING_EMAIL);
        pending.setEmailVerificationCode("482913");
        pending.setEmailVerificationExpiresAt(AppConstants.now().plusMinutes(10));

        User admin = new User();
        admin.setId(1L);
        admin.setUsername("admin");
        admin.setFullName("Ban Giám hiệu");
        admin.setEmail("bgh@thcsnguyenvanlinhcsvc.cloud");
        admin.setRole(Role.ADMIN);
        admin.setEnabled(true);

        when(userRepository.findByEmailIgnoreCase("minh.nv@gmail.com")).thenReturn(Optional.of(pending));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findByRoleAndEnabledTrue(Role.ADMIN)).thenReturn(List.of(admin));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(601L);
            return n;
        });
        when(emailService.buildPendingApprovalAdminNoticeBody(any(User.class))).thenReturn("<p>Pending</p>");

        User verified = userService.verifyRegistrationEmail("minh.nv@gmail.com", "482913");

        assertTrue(verified.isEmailVerified());
        assertNull(verified.getEmailVerificationCode());
        assertEquals(ApprovalStatus.PENDING_APPROVAL, verified.getApprovalStatus());
        assertFalse(verified.isEnabled(), "Must still stay disabled until BGH approves");
        verify(emailService).sendHtmlEmailAsync(eq("bgh@thcsnguyenvanlinhcsvc.cloud"), anyList(), contains("Chờ phê duyệt"), eq("<p>Pending</p>"), eq(601L));
    }

    @Test
    void verifyRegistrationEmail_rejectsWrongAndExpiredOtp() {
        User pending = new User();
        pending.setEmail("minh.nv@gmail.com");
        pending.setEmailVerified(false);
        pending.setApprovalStatus(ApprovalStatus.PENDING_EMAIL);
        pending.setEmailVerificationCode("123456");
        pending.setEmailVerificationExpiresAt(AppConstants.now().plusMinutes(5));

        when(userRepository.findByEmailIgnoreCase("minh.nv@gmail.com")).thenReturn(Optional.of(pending));
        assertThrows(BusinessException.class, () -> userService.verifyRegistrationEmail("minh.nv@gmail.com", "999999"));

        pending.setEmailVerificationExpiresAt(AppConstants.now().minusMinutes(1));
        assertThrows(BusinessException.class, () -> userService.verifyRegistrationEmail("minh.nv@gmail.com", "123456"));
    }

    @Test
    void approveUser_activatesAccountAndSendsApprovalEmail() {
        User admin = new User();
        admin.setId(1L);
        admin.setUsername("admin");
        admin.setPasswordHash("hash");
        admin.setFullName("Ban Giám hiệu");
        admin.setRole(Role.ADMIN);
        admin.setEnabled(true);
        admin.setEmailVerified(true);
        admin.setApprovalStatus(ApprovalStatus.APPROVED);
        CustomUserDetails principal = new CustomUserDetails(admin);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));

        User waiting = new User();
        waiting.setId(99L);
        waiting.setUsername("minh.nv");
        waiting.setFullName("Nguyễn Văn Minh");
        waiting.setEmail("minh.nv@gmail.com");
        waiting.setRole(Role.TEACHER);
        waiting.setEnabled(false);
        waiting.setEmailVerified(true);
        waiting.setApprovalStatus(ApprovalStatus.PENDING_APPROVAL);

        when(userRepository.findWithDepartmentById(99L)).thenReturn(Optional.of(waiting));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(701L);
            return n;
        });
        when(emailService.buildAccountApprovedEmailBody(any(User.class))).thenReturn("<p>Approved</p>");

        User approved = userService.approveUser(99L);

        assertEquals(ApprovalStatus.APPROVED, approved.getApprovalStatus());
        assertTrue(approved.isEnabled());
        assertNotNull(approved.getApprovedAt());
        assertSame(admin, approved.getApprovedBy());
        verify(emailService).sendHtmlEmailAsync(eq("minh.nv@gmail.com"), anyList(), contains("phê duyệt"), eq("<p>Approved</p>"), eq(701L));
    }

    @Test
    void approveUser_rejectsUnverifiedEmail() {
        User unverified = new User();
        unverified.setId(100L);
        unverified.setFullName("Chưa xác nhận");
        unverified.setEmailVerified(false);
        unverified.setApprovalStatus(ApprovalStatus.PENDING_EMAIL);
        when(userRepository.findWithDepartmentById(100L)).thenReturn(Optional.of(unverified));

        assertThrows(BusinessException.class, () -> userService.approveUser(100L));
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerTeacher_validationGuards() {
        validForm.setAgreePolicy(false);
        assertThrows(BusinessException.class, () -> userService.registerTeacher(validForm));

        validForm.setAgreePolicy(true);
        validForm.setCampus("Cơ sở ảo");
        assertThrows(BusinessException.class, () -> userService.registerTeacher(validForm));

        validForm.setCampus("Điểm trường chính");
        validForm.setConfirmPassword("Wrong@123");
        assertThrows(BusinessException.class, () -> userService.registerTeacher(validForm));

        validForm.setConfirmPassword("Secret@123");
        User approved = new User();
        approved.setEmail("minh.nv@gmail.com");
        approved.setApprovalStatus(ApprovalStatus.APPROVED);
        when(userRepository.findByEmailIgnoreCase("minh.nv@gmail.com")).thenReturn(Optional.of(approved));
        assertThrows(BusinessException.class, () -> userService.registerTeacher(validForm));

        when(userRepository.findByEmailIgnoreCase("minh.nv@gmail.com")).thenReturn(Optional.empty());
        when(userRepository.existsByUsernameIgnoreCase("gv.minh")).thenReturn(true);
        assertThrows(BusinessException.class, () -> userService.registerTeacher(validForm));
    }
}
