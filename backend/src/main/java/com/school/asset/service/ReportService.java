// backend/src/main/java/com/school/asset/service/ReportService.java
package com.school.asset.service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.school.asset.config.AppProperties;
import com.school.asset.dto.RecommendationSummaryDto;
import com.school.asset.entity.Asset;
import com.school.asset.entity.Loan;
import com.school.asset.entity.MaintenanceRecord;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.LoanStatus;
import com.school.asset.exception.BusinessException;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.AssetSpecifications;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.MaintenanceRecordRepository;
import com.school.asset.util.AppConstants;
import com.school.asset.util.PdfFontHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;

/**
 * Generates operational Excel (.xlsx) and Vietnamese PDF reports for school asset management.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
public class ReportService {

    private final AssetRepository assetRepository;
    private final LoanRepository loanRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final RecommendationService recommendationService;
    private final AppProperties appProperties;

    @Transactional(readOnly = true)
    public ReportOverview getOverview(LocalDate from, LocalDate to) {
        LocalDate safeTo = to != null ? to : AppConstants.today();
        LocalDate safeFrom = from != null ? from : safeTo.minusDays(90);

        long totalAssets = assetRepository.countByDeletedFalse();
        BigDecimal totalAssetValue = assetRepository.sumPurchasePriceActive();
        List<Loan> periodLoans = loanRepository.findByIssuedAtBetweenOrderByIssuedAtDesc(
                safeFrom.atStartOfDay(), safeTo.atTime(LocalTime.MAX));
        long returnedCount = periodLoans.stream().filter(l -> !l.isOpen()).count();
        long onTimeCount = periodLoans.stream().filter(l -> !l.isOpen() && !l.isLateReturn()).count();
        double onTimeRate = returnedCount > 0 ? Math.round((onTimeCount * 1000.0) / returnedCount) / 10.0 : 100.0;

        List<MaintenanceRecord> periodMaint = maintenanceRecordRepository.findByPerformedAtBetweenOrderByPerformedAtDesc(
                safeFrom.atStartOfDay(), safeTo.atTime(LocalTime.MAX));
        BigDecimal periodMaintCost = periodMaint.stream()
                .map(m -> m.getCost() != null ? m.getCost() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long currentOverdue = loanRepository.countByReturnedAtIsNullAndDueDateBefore(AppConstants.today());

        return new ReportOverview(
                safeFrom, safeTo, totalAssets, totalAssetValue,
                periodLoans.size(), onTimeRate, periodMaint.size(), periodMaintCost, currentOverdue);
    }

    /**
     * Excel export of active assets (optionally filtered by category, location, status).
     */
    @Transactional(readOnly = true)
    public byte[] exportAssetsExcel(Long categoryId, Long locationId, AssetStatus status) {
        List<Asset> assets = assetRepository.findAll(
                AssetSpecifications.filter(null, categoryId, locationId, status, null, null),
                Sort.by(Sort.Direction.ASC, "assetCode"));

        try (XSSFWorkbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            CellStyle headerStyle = buildExcelHeaderStyle(wb);
            CellStyle moneyStyle = buildMoneyStyle(wb);

            Sheet sheet = wb.createSheet("DanhMucThietBi");
            String[] headers = {
                    "STT", "Mã thiết bị", "Tên thiết bị", "Loại thiết bị", "Vị trí",
                    "Hãng", "Model", "Số serial", "Ngày mua", "Nguyên giá (VNĐ)",
                    "Nguồn kinh phí", "Hạn bảo hành", "Trạng thái", "Tình trạng",
                    "Điểm sức khỏe", "Mức sức khỏe", "Rủi ro hỏng 30 ngày (%)"
            };
            writeHeaderRow(sheet, headers, headerStyle);

            for (int i = 0; i < assets.size(); i++) {
                Asset a = assets.get(i);
                Row r = sheet.createRow(i + 1);
                r.createCell(0).setCellValue(i + 1);
                r.createCell(1).setCellValue(a.getAssetCode());
                r.createCell(2).setCellValue(a.getName());
                r.createCell(3).setCellValue(a.getCategory().getName());
                r.createCell(4).setCellValue(a.getLocation() != null ? a.getLocation().getName() : "");
                r.createCell(5).setCellValue(str(a.getBrand()));
                r.createCell(6).setCellValue(str(a.getModel()));
                r.createCell(7).setCellValue(str(a.getSerialNumber()));
                r.createCell(8).setCellValue(a.getPurchaseDate() != null ? a.getPurchaseDate().format(AppConstants.DATE_FORMATTER) : "");
                Cell priceCell = r.createCell(9);
                if (a.getPurchasePrice() != null) {
                    priceCell.setCellValue(a.getPurchasePrice().doubleValue());
                    priceCell.setCellStyle(moneyStyle);
                }
                r.createCell(10).setCellValue(str(a.getFundingSource()));
                r.createCell(11).setCellValue(a.getWarrantyUntil() != null ? a.getWarrantyUntil().format(AppConstants.DATE_FORMATTER) : "");
                r.createCell(12).setCellValue(a.getStatus().getLabel());
                r.createCell(13).setCellValue(a.getConditionLevel().getLabel());
                if (a.getHealthScore() != null) {
                    r.createCell(14).setCellValue(a.getHealthScore());
                }
                r.createCell(15).setCellValue(a.getHealthLevel() != null ? a.getHealthLevel().getLabel() : "");
                if (a.getFailureProbability() != null) {
                    r.createCell(16).setCellValue(Math.round(a.getFailureProbability().doubleValue() * 1000.0) / 10.0);
                }
            }
            autoSizeAll(sheet, headers.length);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            log.error("Failed to export assets Excel", ex);
            throw new BusinessException("Không thể xuất báo cáo danh sách thiết bị Excel.");
        }
    }

    /**
     * Excel export of loans within [from, to].
     */
    @Transactional(readOnly = true)
    public byte[] exportLoansExcel(LocalDate from, LocalDate to) {
        LocalDate safeTo = to != null ? to : AppConstants.today();
        LocalDate safeFrom = from != null ? from : safeTo.minusDays(90);

        List<Loan> loans = loanRepository.findByIssuedAtBetweenOrderByIssuedAtDesc(
                safeFrom.atStartOfDay(), safeTo.atTime(LocalTime.MAX));

        try (XSSFWorkbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            CellStyle headerStyle = buildExcelHeaderStyle(wb);
            Sheet sheet = wb.createSheet("BaoCaoMuonTra");
            String[] headers = {
                    "STT", "Số phiếu", "Mã thiết bị", "Tên thiết bị", "Người mượn",
                    "Tổ / Phòng ban", "Người giao", "Ngày cấp", "Hạn trả", "Ngày trả",
                    "Trạng thái", "Số ngày trễ", "Tình trạng giao", "Tình trạng trả", "Mục đích / Ghi chú"
            };
            writeHeaderRow(sheet, headers, headerStyle);

            LocalDate today = AppConstants.today();
            for (int i = 0; i < loans.size(); i++) {
                Loan l = loans.get(i);
                Row r = sheet.createRow(i + 1);
                r.createCell(0).setCellValue(i + 1);
                r.createCell(1).setCellValue("PM-" + l.getId());
                r.createCell(2).setCellValue(l.getAsset().getAssetCode());
                r.createCell(3).setCellValue(l.getAsset().getName());
                r.createCell(4).setCellValue(l.getBorrower().getFullName());
                r.createCell(5).setCellValue(l.getBorrower().getDepartment() != null ? l.getBorrower().getDepartment().getName() : "");
                r.createCell(6).setCellValue(l.getIssuedBy().getFullName());
                r.createCell(7).setCellValue(l.getIssuedAt().format(AppConstants.DATETIME_FORMATTER));
                r.createCell(8).setCellValue(l.getDueDate().format(AppConstants.DATE_FORMATTER));
                r.createCell(9).setCellValue(l.getReturnedAt() != null ? l.getReturnedAt().format(AppConstants.DATETIME_FORMATTER) : "");
                r.createCell(10).setCellValue(l.isOpen() && l.overdueDaysAt(today) > 0 ? "Quá hạn" : l.getStatus().getLabel());
                long late = l.isOpen() ? l.overdueDaysAt(today) : (l.getLateDays() != null ? l.getLateDays() : 0);
                r.createCell(11).setCellValue(late);
                r.createCell(12).setCellValue(l.getConditionOnIssue().getLabel());
                r.createCell(13).setCellValue(l.getConditionOnReturn() != null ? l.getConditionOnReturn().getLabel() : "");
                r.createCell(14).setCellValue(l.getReturnNote() != null ? l.getReturnNote() : str(l.getPurpose()));
            }
            autoSizeAll(sheet, headers.length);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            log.error("Failed to export loans Excel", ex);
            throw new BusinessException("Không thể xuất báo cáo mượn trả Excel.");
        }
    }

    /**
     * Excel export of currently overdue loans.
     */
    @Transactional(readOnly = true)
    public byte[] exportOverdueExcel() {
        LocalDate today = AppConstants.today();
        List<Loan> overdue = loanRepository.findAllOverdueLoans(LoanStatus.OVERDUE, today);

        try (XSSFWorkbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            CellStyle headerStyle = buildExcelHeaderStyle(wb);
            Sheet sheet = wb.createSheet("ThietBiQuaHan");
            String[] headers = {
                    "STT", "Mã thiết bị", "Tên thiết bị", "Người mượn", "Tổ / Phòng ban",
                    "Điện thoại", "Email", "Ngày cấp", "Hạn trả", "Số ngày quá hạn"
            };
            writeHeaderRow(sheet, headers, headerStyle);

            for (int i = 0; i < overdue.size(); i++) {
                Loan l = overdue.get(i);
                Row r = sheet.createRow(i + 1);
                r.createCell(0).setCellValue(i + 1);
                r.createCell(1).setCellValue(l.getAsset().getAssetCode());
                r.createCell(2).setCellValue(l.getAsset().getName());
                r.createCell(3).setCellValue(l.getBorrower().getFullName());
                r.createCell(4).setCellValue(l.getBorrower().getDepartment() != null ? l.getBorrower().getDepartment().getName() : "");
                r.createCell(5).setCellValue(str(l.getBorrower().getPhone()));
                r.createCell(6).setCellValue(str(l.getBorrower().getEmail()));
                r.createCell(7).setCellValue(l.getIssuedAt().format(AppConstants.DATE_FORMATTER));
                r.createCell(8).setCellValue(l.getDueDate().format(AppConstants.DATE_FORMATTER));
                r.createCell(9).setCellValue(l.overdueDaysAt(today));
            }
            autoSizeAll(sheet, headers.length);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            log.error("Failed to export overdue Excel", ex);
            throw new BusinessException("Không thể xuất danh sách quá hạn Excel.");
        }
    }

    /**
     * Excel export of maintenance & repair records within [from, to].
     */
    @Transactional(readOnly = true)
    public byte[] exportMaintenanceExcel(LocalDate from, LocalDate to) {
        LocalDate safeTo = to != null ? to : AppConstants.today();
        LocalDate safeFrom = from != null ? from : safeTo.minusMonths(12);

        List<MaintenanceRecord> records = maintenanceRecordRepository.findByPerformedAtBetweenOrderByPerformedAtDesc(
                safeFrom.atStartOfDay(), safeTo.atTime(LocalTime.MAX));

        try (XSSFWorkbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            CellStyle headerStyle = buildExcelHeaderStyle(wb);
            CellStyle moneyStyle = buildMoneyStyle(wb);

            Sheet sheet = wb.createSheet("ChiPhiBaoTri");
            String[] headers = {
                    "STT", "Ngày thực hiện", "Mã thiết bị", "Tên thiết bị", "Loại nghiệp vụ",
                    "Trạng thái", "Nội dung", "Đơn vị thực hiện", "Chi phí (VNĐ)", "Tình trạng kết quả"
            };
            writeHeaderRow(sheet, headers, headerStyle);

            BigDecimal totalCost = BigDecimal.ZERO;
            for (int i = 0; i < records.size(); i++) {
                MaintenanceRecord m = records.get(i);
                Row r = sheet.createRow(i + 1);
                r.createCell(0).setCellValue(i + 1);
                r.createCell(1).setCellValue(m.getPerformedAt().format(AppConstants.DATE_FORMATTER));
                r.createCell(2).setCellValue(m.getAsset().getAssetCode());
                r.createCell(3).setCellValue(m.getAsset().getName());
                r.createCell(4).setCellValue(m.getType().getLabel());
                r.createCell(5).setCellValue(m.getStatus().getLabel());
                r.createCell(6).setCellValue(m.getDescription());
                r.createCell(7).setCellValue(str(m.getPerformedBy()));
                Cell costCell = r.createCell(8);
                if (m.getCost() != null) {
                    costCell.setCellValue(m.getCost().doubleValue());
                    costCell.setCellStyle(moneyStyle);
                    totalCost = totalCost.add(m.getCost());
                }
                r.createCell(9).setCellValue(m.getResultCondition() != null ? m.getResultCondition().getLabel() : "");
            }

            Row totalRow = sheet.createRow(records.size() + 1);
            totalRow.createCell(7).setCellValue("TỔNG CHI PHÍ:");
            Cell sumCell = totalRow.createCell(8);
            sumCell.setCellValue(totalCost.doubleValue());
            sumCell.setCellStyle(moneyStyle);

            autoSizeAll(sheet, headers.length);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            log.error("Failed to export maintenance Excel", ex);
            throw new BusinessException("Không thể xuất báo cáo bảo trì Excel.");
        }
    }

    /**
     * Executive Vietnamese A4 PDF report summarizing asset inventory, status, overdue loans, and AI risk budget.
     */
    @Transactional(readOnly = true)
    public byte[] exportSummaryPdf() {
        LocalDate today = AppConstants.today();
        RecommendationSummaryDto rec = recommendationService.buildRecommendations();
        List<Loan> overdueLoans = loanRepository.findAllOverdueLoans(LoanStatus.OVERDUE, today);
        BigDecimal totalValue = assetRepository.sumPurchasePriceActive();

        Color dark = new Color(15, 23, 42);
        Color muted = new Color(71, 85, 105);
        Color border = new Color(203, 213, 225);
        Color headerBg = new Color(241, 245, 249);

        com.lowagie.text.Font titleFont = PdfFontHelper.bold(14f, dark);
        com.lowagie.text.Font sectionFont = PdfFontHelper.bold(10.5f, dark);
        com.lowagie.text.Font labelFont = PdfFontHelper.bold(9f, muted);
        com.lowagie.text.Font bodyFont = PdfFontHelper.regular(9f, dark);
        com.lowagie.text.Font italicFont = PdfFontHelper.italic(8.5f, muted);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 38, 38, 36, 36);
        try {
            PdfWriter.getInstance(doc, out);
            doc.open();

            Paragraph pSchool = new Paragraph(appProperties.getSchoolName().toUpperCase(), sectionFont);
            pSchool.setAlignment(Element.ALIGN_CENTER);
            doc.add(pSchool);

            Paragraph pTitle = new Paragraph("BÁO CÁO TỔNG HỢP TÌNH TRẠNG CƠ SỞ VẬT CHẤT & ĐÁNH GIÁ AI", titleFont);
            pTitle.setAlignment(Element.ALIGN_CENTER);
            pTitle.setSpacingBefore(6f);
            doc.add(pTitle);

            Paragraph pDate = new Paragraph("Ngày lập báo cáo: " + today.format(AppConstants.DATE_FORMATTER), italicFont);
            pDate.setAlignment(Element.ALIGN_CENTER);
            pDate.setSpacingAfter(14f);
            doc.add(pDate);

            // Section 1: Asset status summary
            doc.add(sectionTitle("1. Tổng quan thiết bị theo trạng thái", sectionFont));
            PdfPTable statusTable = new PdfPTable(new float[]{0.35f, 0.15f, 0.35f, 0.15f});
            statusTable.setWidthPercentage(100f);
            statusTable.setSpacingAfter(12f);

            addPdfCell(statusTable, "Tổng số thiết bị hoạt động", labelFont, headerBg, border);
            addPdfCell(statusTable, String.valueOf(assetRepository.countByDeletedFalse()), bodyFont, Color.WHITE, border);
            addPdfCell(statusTable, "Tổng nguyên giá ước tính", labelFont, headerBg, border);
            addPdfCell(statusTable, formatMoney(totalValue), bodyFont, Color.WHITE, border);

            addPdfCell(statusTable, "Sẵn sàng", labelFont, headerBg, border);
            addPdfCell(statusTable, String.valueOf(assetRepository.countByDeletedFalseAndStatus(AssetStatus.AVAILABLE)), bodyFont, Color.WHITE, border);
            addPdfCell(statusTable, "Đang cho mượn", labelFont, headerBg, border);
            addPdfCell(statusTable, String.valueOf(assetRepository.countByDeletedFalseAndStatus(AssetStatus.ON_LOAN)), bodyFont, Color.WHITE, border);

            addPdfCell(statusTable, "Đang bảo trì / sửa chữa", labelFont, headerBg, border);
            addPdfCell(statusTable, String.valueOf(assetRepository.countByDeletedFalseAndStatus(AssetStatus.MAINTENANCE)), bodyFont, Color.WHITE, border);
            addPdfCell(statusTable, "Đang hỏng", labelFont, headerBg, border);
            addPdfCell(statusTable, String.valueOf(assetRepository.countByDeletedFalseAndStatus(AssetStatus.BROKEN)), bodyFont, Color.WHITE, border);

            addPdfCell(statusTable, "Phiếu mượn đang quá hạn", labelFont, headerBg, border);
            addPdfCell(statusTable, String.valueOf(overdueLoans.size()), PdfFontHelper.bold(9f, new Color(185, 28, 28)), Color.WHITE, border);
            addPdfCell(statusTable, "Thiết bị rủi ro cao (AI)", labelFont, headerBg, border);
            addPdfCell(statusTable, String.valueOf(rec.totalAtRisk()), PdfFontHelper.bold(9f, new Color(180, 83, 9)), Color.WHITE, border);

            doc.add(statusTable);

            // Section 2: Category risk & budget estimates
            doc.add(sectionTitle("2. Đề xuất bảo trì & mua sắm thay thế theo loại thiết bị", sectionFont));
            PdfPTable recTable = new PdfPTable(new float[]{0.30f, 0.12f, 0.14f, 0.22f, 0.22f});
            recTable.setWidthPercentage(100f);
            recTable.setSpacingAfter(12f);

            for (String h : new String[]{"Loại thiết bị", "Cần bảo trì", "Thay mới", "Dự toán bảo trì", "Dự toán mua mới"}) {
                addPdfCell(recTable, h, labelFont, headerBg, border);
            }
            if (rec.categoryGroups().isEmpty()) {
                PdfPCell empty = new PdfPCell(new Phrase("Chưa có nhóm thiết bị rủi ro cao.", italicFont));
                empty.setColspan(5);
                empty.setPadding(6f);
                empty.setBorderColor(border);
                recTable.addCell(empty);
            } else {
                for (RecommendationSummaryDto.CategoryGroup g : rec.categoryGroups()) {
                    addPdfCell(recTable, g.categoryName(), bodyFont, Color.WHITE, border);
                    addPdfCell(recTable, String.valueOf(g.maintenanceCount()), bodyFont, Color.WHITE, border);
                    addPdfCell(recTable, String.valueOf(g.retireCount()), bodyFont, Color.WHITE, border);
                    addPdfCell(recTable, formatMoney(g.estimatedMaintenanceCost()), bodyFont, Color.WHITE, border);
                    addPdfCell(recTable, formatMoney(g.estimatedReplacementCost()), bodyFont, Color.WHITE, border);
                }
                addPdfCell(recTable, "TỔNG CỘNG", labelFont, headerBg, border);
                addPdfCell(recTable, String.valueOf(rec.needsMaintenanceCount()), labelFont, headerBg, border);
                addPdfCell(recTable, String.valueOf(rec.retireRecommendedCount()), labelFont, headerBg, border);
                addPdfCell(recTable, formatMoney(rec.totalEstimatedMaintenanceCost()), labelFont, headerBg, border);
                addPdfCell(recTable, formatMoney(rec.totalEstimatedReplacementCost()), labelFont, headerBg, border);
            }
            doc.add(recTable);

            // Section 3: High risk assets top list
            doc.add(sectionTitle("3. Danh sách thiết bị cần ưu tiên xử lý", sectionFont));
            PdfPTable assetTable = new PdfPTable(new float[]{0.18f, 0.30f, 0.12f, 0.14f, 0.26f});
            assetTable.setWidthPercentage(100f);
            assetTable.setSpacingAfter(18f);

            for (String h : new String[]{"Mã TB", "Tên thiết bị", "Điểm SK", "Rủi ro 30d", "Khuyến nghị"}) {
                addPdfCell(assetTable, h, labelFont, headerBg, border);
            }
            List<RecommendationSummaryDto.AssetRiskItem> topItems = rec.assetItems().stream().limit(18).toList();
            if (topItems.isEmpty()) {
                PdfPCell empty = new PdfPCell(new Phrase("Không có thiết bị nào ở mức rủi ro cao.", italicFont));
                empty.setColspan(5);
                empty.setPadding(6f);
                empty.setBorderColor(border);
                assetTable.addCell(empty);
            } else {
                for (RecommendationSummaryDto.AssetRiskItem item : topItems) {
                    Asset a = item.asset();
                    addPdfCell(assetTable, a.getAssetCode(), bodyFont, Color.WHITE, border);
                    addPdfCell(assetTable, a.getName(), bodyFont, Color.WHITE, border);
                    addPdfCell(assetTable, a.getHealthScore() != null ? a.getHealthScore() + "/100" : "-", bodyFont, Color.WHITE, border);
                    String probStr = a.getFailureProbability() != null
                            ? String.format(Locale.US, "%.1f%%", a.getFailureProbability().doubleValue() * 100.0)
                            : "-";
                    addPdfCell(assetTable, probStr, bodyFont, Color.WHITE, border);
                    addPdfCell(assetTable, item.recommendedAction(), bodyFont, Color.WHITE, border);
                }
            }
            doc.add(assetTable);

            // Signatures
            PdfPTable sig = new PdfPTable(2);
            sig.setWidthPercentage(100f);
            addSignBox(sig, "NGƯỜI LẬP BÁO CÁO\n(Tổ Thiết bị)", sectionFont, italicFont);
            addSignBox(sig, "BAN GIÁM HIỆU DUYỆT\n(Ký, ghi rõ họ tên và đóng dấu)", sectionFont, italicFont);
            doc.add(sig);
        } catch (DocumentException ex) {
            log.error("Failed to generate executive summary PDF", ex);
            throw new BusinessException("Không thể tạo báo cáo tổng hợp PDF.");
        } finally {
            doc.close();
        }
        return out.toByteArray();
    }

    private CellStyle buildExcelHeaderStyle(XSSFWorkbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private CellStyle buildMoneyStyle(XSSFWorkbook wb) {
        CellStyle style = wb.createCellStyle();
        DataFormat df = wb.createDataFormat();
        style.setDataFormat(df.getFormat("#,##0"));
        return style;
    }

    private void writeHeaderRow(Sheet sheet, String[] headers, CellStyle style) {
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell c = row.createCell(i);
            c.setCellValue(headers[i]);
            c.setCellStyle(style);
        }
    }

    private void autoSizeAll(Sheet sheet, int count) {
        for (int i = 0; i < count; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private Paragraph sectionTitle(String text, com.lowagie.text.Font font) {
        Paragraph p = new Paragraph(text, font);
        p.setSpacingBefore(4f);
        p.setSpacingAfter(6f);
        return p;
    }

    private void addPdfCell(PdfPTable table, String text, com.lowagie.text.Font font, Color bg, Color border) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "-", font));
        cell.setBackgroundColor(bg);
        cell.setBorderColor(border);
        cell.setPadding(5f);
        table.addCell(cell);
    }

    private void addSignBox(PdfPTable table, String heading, com.lowagie.text.Font headingFont, com.lowagie.text.Font hintFont) {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.NO_BORDER);
        Paragraph p = new Paragraph(heading, headingFont);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setSpacingAfter(46f);
        cell.addElement(p);
        Paragraph p2 = new Paragraph("........................................", hintFont);
        p2.setAlignment(Element.ALIGN_CENTER);
        cell.addElement(p2);
        table.addCell(cell);
    }

    private String formatMoney(BigDecimal amount) {
        if (amount == null) {
            return "0 đ";
        }
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.US);
        nf.setMaximumFractionDigits(0);
        return nf.format(amount) + " đ";
    }

    private String str(String value) {
        return value != null ? value : "";
    }

    public record ReportOverview(
            LocalDate from,
            LocalDate to,
            long totalAssets,
            BigDecimal totalAssetValue,
            int periodLoanCount,
            double onTimeReturnRate,
            int periodMaintenanceCount,
            BigDecimal periodMaintenanceCost,
            long currentOverdueCount
    ) {
    }
}
