// backend/src/main/java/com/school/asset/dto/LocationForm.java
package com.school.asset.dto;

import com.school.asset.entity.Location;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LocationForm {

    private Long id;

    @NotBlank(message = "Tên phòng học / vị trí không được để trống.")
    @Size(max = 150, message = "Tên phòng học / vị trí tối đa 150 ký tự.")
    private String name;

    @Size(max = 50, message = "Khu / tòa nhà / điểm trường tối đa 50 ký tự.")
    private String building;

    @Min(value = 0, message = "Số tầng phải từ 0 trở lên.")
    @Max(value = 30, message = "Số tầng tối đa là 30.")
    private Integer floor;

    @Size(max = 500, message = "Mô tả tối đa 500 ký tự.")
    private String description;

    public static LocationForm fromEntity(Location location) {
        LocationForm form = new LocationForm();
        form.setId(location.getId());
        form.setName(location.getName());
        form.setBuilding(location.getBuilding());
        form.setFloor(location.getFloor());
        form.setDescription(location.getDescription());
        return form;
    }
}
