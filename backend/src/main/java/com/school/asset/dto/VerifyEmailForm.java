// backend/src/main/java/com/school/asset/dto/VerifyEmailForm.java
package com.school.asset.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VerifyEmailForm {

    @NotBlank(message = "Thiếu địa chỉ email cần xác nhận.")
    @Email(message = "Địa chỉ email không đúng định dạng.")
    private String email;

    @NotBlank(message = "Vui lòng nhập mã xác nhận gồm 6 chữ số.")
    @Pattern(regexp = "^\\d{6}$", message = "Mã xác nhận phải gồm đúng 6 chữ số.")
    private String code;
}
