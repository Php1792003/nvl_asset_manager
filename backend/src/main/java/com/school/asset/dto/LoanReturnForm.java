// backend/src/main/java/com/school/asset/dto/LoanReturnForm.java
package com.school.asset.dto;

import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.DamageCause;
import com.school.asset.entity.enums.DamageSeverity;
import com.school.asset.entity.enums.DamagedReturnAction;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class LoanReturnForm {

    @NotNull(message = "Vui lòng chọn tình trạng thiết bị lúc nhận trả.")
    private ConditionLevel conditionOnReturn = ConditionLevel.GOOD;

    @Size(max = 1000, message = "Ghi chú nhận trả tối đa 1000 ký tự.")
    private String returnNote;

    private DamageSeverity damageSeverity = DamageSeverity.MEDIUM;

    private DamageCause damageCause = DamageCause.WEAR_AND_TEAR;

    private DamagedReturnAction damagedAction = DamagedReturnAction.RECORD_ONLY;

    /** Optional AI image classification suggestion shown during return. */
    private String aiLabel;
    private BigDecimal aiConfidence;
}
