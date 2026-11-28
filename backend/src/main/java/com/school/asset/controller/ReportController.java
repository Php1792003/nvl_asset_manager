// backend/src/main/java/com/school/asset/controller/ReportController.java
package com.school.asset.controller;

import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.service.AssetService;
import com.school.asset.service.ReportService;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@Controller
@RequestMapping("/reports")
@RequiredArgsConstructor
public class ReportController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReportService reportService;
    private final AssetService assetService;

    @GetMapping
    public String reportsHub(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                             Model model) {
        ReportService.ReportOverview overview = reportService.getOverview(from, to);
        model.addAttribute("overview", overview);
        model.addAttribute("categories", assetService.findAllCategories());
        model.addAttribute("locations", assetService.findAllLocations());
        model.addAttribute("statuses", AssetStatus.values());
        return "reports/index";
    }

    @GetMapping("/assets.xlsx")
    public ResponseEntity<byte[]> exportAssetsExcel(@RequestParam(required = false) Long categoryId,
                                                    @RequestParam(required = false) Long locationId,
                                                    @RequestParam(required = false) AssetStatus status) {
        byte[] bytes = reportService.exportAssetsExcel(categoryId, locationId, status);
        return xlsxResponse(bytes, "danh-muc-thiet-bi-" + AppConstants.today() + ".xlsx");
    }

    @GetMapping("/loans.xlsx")
    public ResponseEntity<byte[]> exportLoansExcel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        byte[] bytes = reportService.exportLoansExcel(from, to);
        return xlsxResponse(bytes, "bao-cao-muon-tra-" + AppConstants.today() + ".xlsx");
    }

    @GetMapping("/overdue.xlsx")
    public ResponseEntity<byte[]> exportOverdueExcel() {
        byte[] bytes = reportService.exportOverdueExcel();
        return xlsxResponse(bytes, "thiet-bi-qua-han-" + AppConstants.today() + ".xlsx");
    }

    @GetMapping("/maintenance.xlsx")
    public ResponseEntity<byte[]> exportMaintenanceExcel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        byte[] bytes = reportService.exportMaintenanceExcel(from, to);
        return xlsxResponse(bytes, "bao-cao-bao-tri-" + AppConstants.today() + ".xlsx");
    }

    @GetMapping("/summary.pdf")
    public ResponseEntity<byte[]> exportSummaryPdf() {
        byte[] bytes = reportService.exportSummaryPdf();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.inline()
                .filename("bao-cao-tong-hop-csvc-" + AppConstants.today() + ".pdf", StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(bytes);
    }

    private ResponseEntity<byte[]> xlsxResponse(byte[] bytes, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(XLSX_MEDIA_TYPE);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(bytes);
    }
}
