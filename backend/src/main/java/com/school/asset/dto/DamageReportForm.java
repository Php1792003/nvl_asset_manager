// backend/src/main/java/com/school/asset/dto/DamageReportForm.java
package com.school.asset.dto;

import com.school.asset.entity.enums.DamageSeverity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DamageReportForm {

    @NotNull(message = "Vui lòng chọn thiết bị bị hỏng.")
    private Long assetId;

    @NotBlank(message = "Vui lòng mô tả chi tiết tình trạng hư hỏng.")
    @Size(max = 1000, message = "Mô tả tối đa 1000 ký tự.")
    private String description;

    @NotNull(message = "Vui lòng chọn mức độ nghiêm trọng.")
    private DamageSeverity severity = DamageSeverity.MEDIUM;
}
