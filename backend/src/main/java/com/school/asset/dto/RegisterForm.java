// backend/src/main/java/com/school/asset/dto/RegisterForm.java
package com.school.asset.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RegisterForm {

    @NotBlank(message = "Vui lòng nhập họ và tên.")
    @Size(min = 2, max = 150, message = "Họ và tên phải từ 2 đến 150 ký tự.")
    private String fullName;

    @NotBlank(message = "Vui lòng nhập tên đăng nhập.")
    @Size(min = 3, max = 50, message = "Tên đăng nhập phải từ 3 đến 50 ký tự.")
    @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "Tên đăng nhập chỉ gồm chữ không dấu, số, dấu chấm (.), gạch dưới (_) hoặc gạch ngang (-).")
    private String username;

    @NotBlank(message = "Vui lòng chọn điểm trường công tác.")
    @Size(max = 100)
    private String campus;

    @NotBlank(message = "Vui lòng nhập địa chỉ email để nhận thông báo.")
    @Email(message = "Địa chỉ email không đúng định dạng.")
    @Size(max = 150, message = "Địa chỉ email tối đa 150 ký tự.")
    private String email;

    @NotBlank(message = "Vui lòng chọn môn đang giảng dạy.")
    @Size(max = 150)
    private String teachingSubject;

    @NotBlank(message = "Vui lòng nhập mật khẩu.")
    @Size(min = 6, max = 100, message = "Mật khẩu phải có từ 6 đến 100 ký tự.")
    private String password;

    @NotBlank(message = "Vui lòng xác nhận lại mật khẩu.")
    @Size(max = 100)
    private String confirmPassword;

    @AssertTrue(message = "Bạn cần đồng ý tuân thủ chính sách và điều khoản của hệ thống.")
    private boolean agreePolicy;
}
