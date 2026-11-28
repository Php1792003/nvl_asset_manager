// backend/src/main/java/com/school/asset/dto/MaintenanceCreateForm.java
package com.school.asset.dto;

import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.MaintenanceType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
public class MaintenanceCreateForm {

    @NotNull(message = "Vui lòng chọn thiết bị.")
    private Long assetId;

    private Long damageReportId;

    @NotNull(message = "Vui lòng chọn loại bảo trì / sửa chữa.")
    private MaintenanceType type = MaintenanceType.REPAIR;

    @NotBlank(message = "Vui lòng nhập nội dung bảo trì / sửa chữa.")
    @Size(max = 1000, message = "Nội dung tối đa 1000 ký tự.")
    private String description;

    @DecimalMin(value = "0", message = "Chi phí không được âm.")
    private BigDecimal cost;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate performedDate;

    @Size(max = 150, message = "Tên đơn vị/người thực hiện tối đa 150 ký tự.")
    private String performedBy;

    private boolean completeImmediately = false;

    private ConditionLevel resultCondition = ConditionLevel.GOOD;
}
