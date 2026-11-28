// backend/src/main/java/com/school/asset/dto/AssetForm.java
package com.school.asset.dto;

import com.school.asset.entity.Asset;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
public class AssetForm {

    private Long id;

    private String assetCode;

    @NotBlank(message = "Tên thiết bị không được để trống.")
    @Size(max = 200, message = "Tên thiết bị tối đa 200 ký tự.")
    private String name;

    @NotNull(message = "Vui lòng chọn loại thiết bị.")
    private Long categoryId;

    private Long locationId;

    @Size(max = 100, message = "Hãng sản xuất tối đa 100 ký tự.")
    private String brand;

    @Size(max = 100, message = "Model tối đa 100 ký tự.")
    private String model;

    @Size(max = 100, message = "Số serial tối đa 100 ký tự.")
    private String serialNumber;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate purchaseDate;

    @DecimalMin(value = "0", message = "Nguyên giá không được âm.")
    private BigDecimal purchasePrice;

    @Size(max = 150, message = "Nguồn kinh phí tối đa 150 ký tự.")
    private String fundingSource;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate warrantyUntil;

    private AssetStatus status = AssetStatus.AVAILABLE;

    @NotNull(message = "Vui lòng chọn tình trạng thiết bị.")
    private ConditionLevel conditionLevel = ConditionLevel.GOOD;

    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự.")
    private String note;

    private String existingImageUrl;

    private boolean removeImage = false;

    public static AssetForm fromEntity(Asset asset) {
        AssetForm form = new AssetForm();
        form.setId(asset.getId());
        form.setAssetCode(asset.getAssetCode());
        form.setName(asset.getName());
        form.setCategoryId(asset.getCategory() != null ? asset.getCategory().getId() : null);
        form.setLocationId(asset.getLocation() != null ? asset.getLocation().getId() : null);
        form.setBrand(asset.getBrand());
        form.setModel(asset.getModel());
        form.setSerialNumber(asset.getSerialNumber());
        form.setPurchaseDate(asset.getPurchaseDate());
        form.setPurchasePrice(asset.getPurchasePrice());
        form.setFundingSource(asset.getFundingSource());
        form.setWarrantyUntil(asset.getWarrantyUntil());
        form.setStatus(asset.getStatus());
        form.setConditionLevel(asset.getConditionLevel());
        form.setNote(asset.getNote());
        form.setExistingImageUrl(asset.getImageUrl());
        return form;
    }
}
