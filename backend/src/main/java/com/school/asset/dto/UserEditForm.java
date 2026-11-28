// backend/src/main/java/com/school/asset/dto/UserEditForm.java
package com.school.asset.dto;

import com.school.asset.entity.User;
import com.school.asset.entity.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UserEditForm {

    private Long id;

    private String username;

    @NotBlank(message = "Họ và tên không được để trống.")
    @Size(max = 150, message = "Họ và tên tối đa 150 ký tự.")
    private String fullName;

    @Email(message = "Địa chỉ email không hợp lệ.")
    @Size(max = 150, message = "Email tối đa 150 ký tự.")
    private String email;

    @Pattern(regexp = "^$|^[0-9+\\-\\s()]{8,20}$", message = "Số điện thoại không hợp lệ.")
    private String phone;

    private Long departmentId;

    @NotNull(message = "Vui lòng chọn vai trò.")
    private Role role;

    private boolean enabled;

    /** Optional: when filled, resets the user's password. */
    @Size(max = 100, message = "Mật khẩu mới tối đa 100 ký tự.")
    private String newPassword;

    public static UserEditForm fromEntity(User user) {
        UserEditForm form = new UserEditForm();
        form.setId(user.getId());
        form.setUsername(user.getUsername());
        form.setFullName(user.getFullName());
        form.setEmail(user.getEmail());
        form.setPhone(user.getPhone());
        form.setDepartmentId(user.getDepartment() != null ? user.getDepartment().getId() : null);
        form.setRole(user.getRole());
        form.setEnabled(user.isEnabled());
        return form;
    }
}
