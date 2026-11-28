// backend/src/main/java/com/school/asset/controller/MaintenanceController.java
package com.school.asset.controller;

import com.school.asset.dto.MaintenanceCompleteForm;
import com.school.asset.dto.MaintenanceCreateForm;
import com.school.asset.entity.Asset;
import com.school.asset.entity.DamageReport;
import com.school.asset.entity.MaintenanceRecord;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.MaintenanceStatus;
import com.school.asset.entity.enums.MaintenanceType;
import com.school.asset.exception.BusinessException;
import com.school.asset.service.DamageReportService;
import com.school.asset.service.MaintenanceService;
import com.school.asset.util.AppConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/maintenance")
@RequiredArgsConstructor
public class MaintenanceController {

    private final MaintenanceService maintenanceService;
    private final DamageReportService damageReportService;

    @GetMapping
    public String listMaintenance(@RequestParam(required = false) MaintenanceStatus status,
                                  @RequestParam(defaultValue = "0") int page,
                                  Model model) {
        Page<MaintenanceRecord> recordsPage = maintenanceService.findRecords(status, page);
        model.addAttribute("recordsPage", recordsPage);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", MaintenanceStatus.values());
        model.addAttribute("conditions", ConditionLevel.values());
        model.addAttribute("inProgressCount", maintenanceService.countInProgress());
        model.addAttribute("costLast12Months", maintenanceService.sumCostLast12Months());
        return "maintenance/list";
    }

    @GetMapping("/new")
    public String newMaintenanceForm(@RequestParam(required = false) Long assetId,
                                     @RequestParam(required = false) Long damageReportId,
                                     Model model) {
        MaintenanceCreateForm form = new MaintenanceCreateForm();
        form.setPerformedDate(AppConstants.today());
        form.setAssetId(assetId);
        form.setDamageReportId(damageReportId);

        if (damageReportId != null) {
            DamageReport dr = damageReportService.getById(damageReportId);
            form.setType(MaintenanceType.REPAIR);
            form.setAssetId(dr.getAsset().getId());
            form.setDescription("Sửa chữa theo báo hỏng #" + dr.getId() + ": " + dr.getDescription());
        } else if (assetId != null) {
            boolean isRepairable = maintenanceService.findRepairableAssets().stream()
                    .anyMatch(a -> a.getId().equals(assetId));
            if (!isRepairable) {
                form.setType(MaintenanceType.INSPECTION);
            }
        }

        populateFormOptions(model);
        model.addAttribute("form", form);
        return "maintenance/form";
    }

    @PostMapping
    public String createMaintenance(@Valid @ModelAttribute("form") MaintenanceCreateForm form,
                                    BindingResult bindingResult,
                                    Model model,
                                    RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateFormOptions(model);
            return "maintenance/form";
        }
        try {
            MaintenanceRecord saved = maintenanceService.createRecord(form);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã tạo phiếu " + saved.getType().getLabel().toLowerCase() + " cho thiết bị "
                            + saved.getAsset().getAssetCode() + ".");
            return "redirect:/maintenance";
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormOptions(model);
            return "maintenance/form";
        }
    }

    @PostMapping("/{id}/complete")
    public String completeMaintenance(@PathVariable Long id,
                                      @Valid @ModelAttribute MaintenanceCompleteForm form,
                                      BindingResult bindingResult,
                                      RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    bindingResult.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/maintenance";
        }
        try {
            MaintenanceRecord completed = maintenanceService.completeRecord(id, form);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã hoàn tất bảo trì thiết bị " + completed.getAsset().getAssetCode()
                            + " (trạng thái hiện tại: " + completed.getAsset().getStatus().getLabel() + ").");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/maintenance";
    }

    private void populateFormOptions(Model model) {
        List<Asset> maintainableAssets = maintenanceService.findMaintainableAssets();
        Map<Long, DamageReport> activeDamageMap = maintenanceService.findActiveDamageReportsByAssetId();
        Set<Long> repairableAssetIds = maintainableAssets.stream()
                .filter(a -> a.getStatus() == AssetStatus.BROKEN || activeDamageMap.containsKey(a.getId()))
                .map(Asset::getId)
                .collect(Collectors.toSet());

        model.addAttribute("assets", maintainableAssets);
        model.addAttribute("activeDamageMap", activeDamageMap);
        model.addAttribute("repairableAssetIds", repairableAssetIds);
        model.addAttribute("types", MaintenanceType.values());
        model.addAttribute("conditions", ConditionLevel.values());
    }
}
