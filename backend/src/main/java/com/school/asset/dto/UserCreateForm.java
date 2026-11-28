// backend/src/main/java/com/school/asset/dto/UserCreateForm.java
package com.school.asset.dto;

import com.school.asset.entity.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserCreateForm {

    @NotBlank(message = "Tên đăng nhập không được để trống.")
    @Size(min = 3, max = 50, message = "Tên đăng nhập phải từ 3 đến 50 ký tự.")
    @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "Tên đăng nhập chỉ gồm chữ, số và các ký tự . _ -")
    private String username;

    @NotBlank(message = "Mật khẩu không được để trống.")
    @Size(min = 6, max = 100, message = "Mật khẩu phải từ 6 đến 100 ký tự.")
    private String password;

    @NotBlank(message = "Vui lòng nhập lại mật khẩu.")
    private String confirmPassword;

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
    private Role role = Role.TEACHER;

    private boolean enabled = true;
}
