// backend/src/main/java/com/school/asset/dto/MaintenanceCompleteForm.java
package com.school.asset.dto;

import com.school.asset.entity.enums.ConditionLevel;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class MaintenanceCompleteForm {

    @DecimalMin(value = "0", message = "Chi phí không được âm.")
    private BigDecimal cost;

    @Size(max = 150, message = "Tên đơn vị thực hiện tối đa 150 ký tự.")
    private String performedBy;

    @NotNull(message = "Vui lòng chọn tình trạng thiết bị sau sửa chữa.")
    private ConditionLevel resultCondition = ConditionLevel.GOOD;

    @Size(max = 500, message = "Ghi chú kết quả tối đa 500 ký tự.")
    private String completionNote;
}
