// backend/src/main/java/com/school/asset/service/UserService.java
package com.school.asset.service;

import com.school.asset.dto.ChangePasswordForm;
import com.school.asset.dto.UserCreateForm;
import com.school.asset.dto.UserEditForm;
import com.school.asset.dto.UserOptionDto;
import com.school.asset.entity.Department;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.Role;
import com.school.asset.exception.BusinessException;
import com.school.asset.exception.ResourceNotFoundException;
import com.school.asset.repository.DepartmentRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.SecurityUtils;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final LoanRepository loanRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public Page<User> searchUsers(String keyword, Role role, Boolean enabled, Pageable pageable) {
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        return userRepository.searchUsers(normalizedKeyword, role, enabled, pageable);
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
