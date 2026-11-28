// backend/src/main/java/com/school/asset/dto/LoanIssueForm.java
package com.school.asset.dto;

import com.school.asset.entity.enums.ConditionLevel;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Getter
@Setter
public class LoanIssueForm {

    @NotNull(message = "Vui lòng chọn thiết bị cần cấp phát.")
    private Long assetId;

    @NotNull(message = "Vui lòng chọn người nhận thiết bị.")
    private Long borrowerId;

    @NotNull(message = "Vui lòng chọn ngày trả dự kiến.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dueDate;

    @Size(max = 500, message = "Mục đích sử dụng tối đa 500 ký tự.")
    private String purpose;

    @NotNull(message = "Vui lòng chọn tình trạng thiết bị lúc giao.")
    private ConditionLevel conditionOnIssue = ConditionLevel.GOOD;
}
