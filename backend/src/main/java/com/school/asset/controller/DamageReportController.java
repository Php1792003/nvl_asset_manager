// backend/src/main/java/com/school/asset/controller/DamageReportController.java
package com.school.asset.controller;

import com.school.asset.dto.DamageReportForm;
import com.school.asset.entity.DamageReport;
import com.school.asset.entity.enums.DamageSeverity;
import com.school.asset.entity.enums.DamageStatus;
import com.school.asset.exception.BusinessException;
import com.school.asset.service.DamageReportService;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/damage-reports")
@RequiredArgsConstructor
public class DamageReportController {

    private final DamageReportService damageReportService;

    @GetMapping
    public String listReports(@RequestParam(required = false) DamageStatus status,
                              @RequestParam(defaultValue = "0") int page,
                              Model model) {
        Page<DamageReport> reportsPage = damageReportService.findReportsForCurrentUser(status, page);
        model.addAttribute("reportsPage", reportsPage);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", DamageStatus.values());
        return "damage/list";
    }

    @GetMapping("/new")
    public String newReportForm(@RequestParam(required = false) Long assetId, Model model) {
        DamageReportForm form = new DamageReportForm();
        form.setAssetId(assetId);
        model.addAttribute("form", form);
        model.addAttribute("assets", damageReportService.findAllActiveAssets());
        model.addAttribute("severities", DamageSeverity.values());
        return "damage/form";
    }

    @PostMapping
    public String createReport(@Valid @ModelAttribute("form") DamageReportForm form,
                               BindingResult bindingResult,
                               @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
                               Model model,
                               RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("assets", damageReportService.findAllActiveAssets());
            model.addAttribute("severities", DamageSeverity.values());
            return "damage/form";
        }
        try {
            DamageReport saved = damageReportService.createReport(form, imageFile);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã gửi báo hỏng cho thiết bị " + saved.getAsset().getAssetCode()
                            + ". Tổ Thiết bị sẽ kiểm tra và xử lý sớm.");
            return "redirect:/damage-reports";
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("assets", damageReportService.findAllActiveAssets());
            model.addAttribute("severities", DamageSeverity.values());
            return "damage/form";
        }
    }

    @PostMapping("/{id}/status")
    public String updateStatus(@PathVariable Long id,
                               @RequestParam DamageStatus status,
                               @RequestParam(required = false) String resolutionNote,
                               RedirectAttributes redirectAttributes) {
        try {
            DamageReport updated = damageReportService.updateStatus(id, status, resolutionNote);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã cập nhật trạng thái báo hỏng #" + updated.getId() + " thành \"" + status.getLabel() + "\".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/damage-reports";
    }
}
