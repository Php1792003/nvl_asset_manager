// backend/src/main/java/com/school/asset/controller/AssetController.java
package com.school.asset.controller;

import com.school.asset.config.AppProperties;
import com.school.asset.dto.AssetForm;
import com.school.asset.dto.AssetImportResult;
import com.school.asset.dto.HealthPointDto;
import com.school.asset.dto.QrPrintRequest;
import com.school.asset.entity.Asset;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.HealthLevel;
import com.school.asset.exception.BusinessException;
import com.school.asset.repository.DamageReportRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.MaintenanceRecordRepository;
import com.school.asset.security.SecurityUtils;
import com.school.asset.service.AssetExcelService;
import com.school.asset.service.AssetService;
import com.school.asset.service.AuditLogService;
import com.school.asset.service.QrService;
import com.school.asset.util.AppConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

@Controller
@RequestMapping("/assets")
@RequiredArgsConstructor
public class AssetController {

    private final AssetService assetService;
    private final AssetExcelService assetExcelService;
    private final QrService qrService;
    private final LoanRepository loanRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final DamageReportRepository damageReportRepository;
    private final AuditLogService auditLogService;
    private final AppProperties appProperties;

    @GetMapping
    public String listAssets(@RequestParam(required = false) String keyword,
                             @RequestParam(required = false) Long categoryId,
                             @RequestParam(required = false) Long locationId,
                             @RequestParam(required = false) AssetStatus status,
                             @RequestParam(required = false) ConditionLevel condition,
                             @RequestParam(required = false) HealthLevel healthLevel,
                             @RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "assetCode") String sort,
                             @RequestParam(defaultValue = "asc") String dir,
                             Model model) {
        Page<Asset> assetsPage = assetService.searchAssets(
                keyword, categoryId, locationId, status, condition, healthLevel, page, sort, dir);

        model.addAttribute("assetsPage", assetsPage);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("selectedLocationId", locationId);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedCondition", condition);
        model.addAttribute("selectedHealthLevel", healthLevel);
        model.addAttribute("sort", sort);
        model.addAttribute("dir", dir);
        model.addAttribute("reverseDir", "asc".equalsIgnoreCase(dir) ? "desc" : "asc");

        model.addAttribute("categories", assetService.findAllCategories());
        model.addAttribute("locations", assetService.findAllLocations());
        model.addAttribute("statuses", AssetStatus.values());
        model.addAttribute("conditions", ConditionLevel.values());
        model.addAttribute("healthLevels", HealthLevel.values());
        model.addAttribute("qrLabelDefaults", appProperties.getQr().getLabel());
        return "assets/list";
    }

    @GetMapping("/new")
    public String newAssetForm(@RequestParam(required = false) Long locationId, Model model) {
        AssetForm form = new AssetForm();
        if (locationId != null) {
            form.setLocationId(locationId);
        }
        model.addAttribute("form", form);
        populateFormOptions(model, false);
        return "assets/form";
    }

    @PostMapping("/new")
    public String createAsset(@Valid @ModelAttribute("form") AssetForm form,
                              BindingResult bindingResult,
                              @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
                              Model model,
                              RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateFormOptions(model, false);
            return "assets/form";
        }
        try {
            Asset created = assetService.createAsset(form, imageFile);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã thêm thiết bị " + created.getAssetCode() + " - " + created.getName() + ".");
            return "redirect:/assets/" + created.getId();
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormOptions(model, false);
            return "assets/form";
        }
    }

    @GetMapping("/{id}")
    public String assetDetail(@PathVariable Long id, Model model) {
        Asset asset = assetService.getActiveById(id);
        model.addAttribute("asset", asset);
        model.addAttribute("today", AppConstants.today());
        model.addAttribute("scanUrl", qrService.buildScanUrl(asset));
        model.addAttribute("riskFactors", assetService.parseRiskFactors(asset.getRiskFactors()));
        model.addAttribute("activeLoan", loanRepository.findFirstByAssetIdAndReturnedAtIsNull(id).orElse(null));
        model.addAttribute("loans", loanRepository.findByAssetIdOrderByIssuedAtDesc(id));
        model.addAttribute("maintenanceRecords", maintenanceRecordRepository.findByAssetIdOrderByPerformedAtDesc(id));
        model.addAttribute("damageReports", damageReportRepository.findByAssetIdOrderByCreatedAtDesc(id));

        if (SecurityUtils.isManagerOrAdmin()) {
            model.addAttribute("auditLogs", auditLogService.findEntityHistory("ASSET", id));
        } else {
            model.addAttribute("auditLogs", Collections.emptyList());
        }
        return "assets/detail";
    }

    @GetMapping("/{id}/health-history")
    @ResponseBody
    public List<HealthPointDto> healthHistory(@PathVariable Long id) {
        return assetService.getHealthHistory(id);
    }

    @GetMapping("/{id}/edit")
    public String editAssetForm(@PathVariable Long id, Model model) {
        Asset asset = assetService.getActiveById(id);
        model.addAttribute("form", AssetForm.fromEntity(asset));
        model.addAttribute("hasOpenLoan", loanRepository.existsByAssetIdAndReturnedAtIsNull(id));
        populateFormOptions(model, true);
        return "assets/form";
    }

    @PostMapping("/{id}/edit")
    public String updateAsset(@PathVariable Long id,
                              @Valid @ModelAttribute("form") AssetForm form,
                              BindingResult bindingResult,
                              @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
                              Model model,
                              RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            Asset existing = assetService.getActiveById(id);
            form.setId(existing.getId());
            form.setAssetCode(existing.getAssetCode());
            form.setExistingImageUrl(existing.getImageUrl());
            model.addAttribute("hasOpenLoan", loanRepository.existsByAssetIdAndReturnedAtIsNull(id));
            populateFormOptions(model, true);
            return "assets/form";
        }
        try {
            Asset updated = assetService.updateAsset(id, form, imageFile);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã cập nhật thiết bị " + updated.getAssetCode() + ".");
            return "redirect:/assets/" + updated.getId();
        } catch (BusinessException ex) {
            Asset existing = assetService.getActiveById(id);
            form.setId(existing.getId());
            form.setAssetCode(existing.getAssetCode());
            form.setExistingImageUrl(existing.getImageUrl());
            model.addAttribute("hasOpenLoan", loanRepository.existsByAssetIdAndReturnedAtIsNull(id));
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormOptions(model, true);
            return "assets/form";
        }
    }

    @PostMapping("/{id}/delete")
    public String deleteAsset(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            assetService.softDeleteAsset(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa thiết bị khỏi danh sách hoạt động.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/assets";
    }

    @GetMapping("/{id}/qr.png")
    public ResponseEntity<byte[]> qrPng(@PathVariable Long id,
                                        @RequestParam(required = false) Integer size,
                                        @RequestParam(defaultValue = "false") boolean download) {
        Asset asset = assetService.getActiveById(id);
        byte[] png = qrService.generateQrPngWithLabel(asset, size);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_PNG);
        String filename = "QR-" + asset.getAssetCode() + ".png";
        ContentDisposition disposition = download
                ? ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build()
                : ContentDisposition.inline().filename(filename, StandardCharsets.UTF_8).build();
        headers.setContentDisposition(disposition);
        headers.setCacheControl("no-cache, no-store, must-revalidate");

        return ResponseEntity.ok().headers(headers).body(png);
    }

    @PostMapping("/{id}/qr/regenerate")
    public String regenerateQr(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        Asset updated = assetService.regenerateQrToken(id);
        redirectAttributes.addFlashAttribute("successMessage",
                "Đã sinh lại mã QR mới cho thiết bị " + updated.getAssetCode() + ". Mã QR cũ đã bị vô hiệu hóa.");
        return "redirect:/assets/" + id;
    }

    @PostMapping("/qr/print")
    public ResponseEntity<byte[]> printBatchQrPdf(@ModelAttribute QrPrintRequest printRequest) {
        List<Asset> assets = assetService.findAssetsForQrPrint(printRequest.getAssetIds());
        byte[] pdf = qrService.generateBatchQrPdf(assets, printRequest);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.inline()
                .filename("tem-qr-thiet-bi.pdf", StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(pdf);
    }

    @GetMapping("/import")
    public String importPage(Model model) {
        model.addAttribute("categories", assetService.findAllCategories());
        model.addAttribute("locations", assetService.findAllLocations());
        return "assets/import";
    }

    @GetMapping("/import/template")
    public ResponseEntity<byte[]> downloadImportTemplate() {
        byte[] xlsx = assetExcelService.generateImportTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("mau-nhap-thiet-bi.xlsx", StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(xlsx);
    }

    @PostMapping("/import")
    public String importExcel(@RequestParam("file") MultipartFile file, Model model) {
        model.addAttribute("categories", assetService.findAllCategories());
        model.addAttribute("locations", assetService.findAllLocations());
        try {
            AssetImportResult result = assetExcelService.importFromExcel(file);
            model.addAttribute("importResult", result);
            if (result.getSuccessCount() > 0 && result.getErrorCount() == 0) {
                model.addAttribute("successMessage",
                        "Nhập thành công toàn bộ " + result.getSuccessCount() + " thiết bị từ Excel.");
            } else if (result.getSuccessCount() > 0) {
                model.addAttribute("warningMessage",
                        "Đã nhập thành công " + result.getSuccessCount() + "/" + result.getTotalRows()
                                + " thiết bị. Có " + result.getErrorCount() + " dòng lỗi, vui lòng xem chi tiết bên dưới.");
            } else {
                model.addAttribute("errorMessage",
                        "Không có dòng nào được nhập thành công. Vui lòng kiểm tra bảng lỗi chi tiết bên dưới.");
            }
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
        }
        return "assets/import";
    }

    private void populateFormOptions(Model model, boolean isEdit) {
        model.addAttribute("categories", assetService.findAllCategories());
        model.addAttribute("locations", assetService.findAllLocations());
        model.addAttribute("statuses", AssetStatus.values());
        model.addAttribute("conditions", ConditionLevel.values());
        model.addAttribute("isEdit", isEdit);
    }
}
