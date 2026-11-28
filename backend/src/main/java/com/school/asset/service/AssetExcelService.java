// backend/src/main/java/com/school/asset/service/AssetExcelService.java
package com.school.asset.service;

import com.school.asset.dto.AssetForm;
import com.school.asset.dto.AssetImportResult;
import com.school.asset.entity.Asset;
import com.school.asset.entity.Category;
import com.school.asset.entity.Location;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.exception.BusinessException;
import com.school.asset.repository.CategoryRepository;
import com.school.asset.repository.LocationRepository;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Generates Excel import templates and imports assets row-by-row with detailed error reporting.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssetExcelService {

    private static final String[] HEADERS = {
            "Tên thiết bị (*)",
            "Loại thiết bị (*)",
            "Vị trí",
            "Hãng sản xuất",
            "Model",
            "Số serial",
            "Ngày mua (dd/MM/yyyy)",
            "Nguyên giá (VNĐ)",
            "Nguồn kinh phí",
            "Hạn bảo hành (dd/MM/yyyy)",
            "Tình trạng (GOOD/FAIR/POOR/DAMAGED)",
            "Ghi chú"
    };

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            AppConstants.DATE_FORMATTER,
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd-MM-yyyy")
    );

    private final CategoryRepository categoryRepository;
    private final LocationRepository locationRepository;
    private final AssetService assetService;
    private final AuditLogService auditLogService;

    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public byte[] generateImportTemplate() {
        List<Category> categories = categoryRepository.findAllByOrderByNameAsc();
        List<Location> locations = locationRepository.findAllByOrderByNameAsc();

        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // Sheet 1: Data template
            Sheet dataSheet = workbook.createSheet("DanhSachThietBi");
            Row headerRow = dataSheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            String sampleCategory = categories.isEmpty() ? "Máy chiếu" : categories.get(0).getName();
            String sampleLocation = locations.isEmpty() ? "Kho thiết bị" : locations.get(0).getName();

            Row ex1 = dataSheet.createRow(1);
            ex1.createCell(0).setCellValue("Máy chiếu Epson EB-E01 - Mẫu");
            ex1.createCell(1).setCellValue(sampleCategory);
            ex1.createCell(2).setCellValue(sampleLocation);
            ex1.createCell(3).setCellValue("Epson");
            ex1.createCell(4).setCellValue("EB-E01");
            ex1.createCell(5).setCellValue("SN-DEMO-001");
            ex1.createCell(6).setCellValue("15/08/2025");
            ex1.createCell(7).setCellValue(9500000);
            ex1.createCell(8).setCellValue("Ngân sách nhà nước");
            ex1.createCell(9).setCellValue("15/08/2027");
            ex1.createCell(10).setCellValue("GOOD");
            ex1.createCell(11).setCellValue("Dòng mẫu - có thể xóa hoặc chỉnh sửa trước khi nhập");

            for (int i = 0; i < HEADERS.length; i++) {
                dataSheet.autoSizeColumn(i);
            }

            // Sheet 2: Reference lookup values
            Sheet refSheet = workbook.createSheet("DanhMucThamChieu");
            Row refHeader = refSheet.createRow(0);
            Cell c0 = refHeader.createCell(0);
            c0.setCellValue("Loại thiết bị hợp lệ");
            c0.setCellStyle(headerStyle);
            Cell c1 = refHeader.createCell(1);
            c1.setCellValue("Vị trí hợp lệ");
            c1.setCellStyle(headerStyle);
            Cell c2 = refHeader.createCell(2);
            c2.setCellValue("Mã tình trạng hợp lệ");
            c2.setCellStyle(headerStyle);

            ConditionLevel[] conditions = ConditionLevel.values();
            int maxRefRows = Math.max(Math.max(categories.size(), locations.size()), conditions.length);
            for (int r = 0; r < maxRefRows; r++) {
                Row row = refSheet.createRow(r + 1);
                if (r < categories.size()) {
                    row.createCell(0).setCellValue(categories.get(r).getName());
                }
                if (r < locations.size()) {
                    row.createCell(1).setCellValue(locations.get(r).getName());
                }
                if (r < conditions.length) {
                    row.createCell(2).setCellValue(conditions[r].name() + " (" + conditions[r].getLabel() + ")");
                }
            }
            refSheet.autoSizeColumn(0);
            refSheet.autoSizeColumn(1);
            refSheet.autoSizeColumn(2);

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            log.error("Failed to generate Excel import template", ex);
            throw new BusinessException("Không thể tạo tệp mẫu Excel.");
        }
    }

    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public AssetImportResult importFromExcel(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Vui lòng chọn tệp Excel (.xlsx hoặc .xls) để nhập dữ liệu.");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || (!filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")
                && !filename.toLowerCase(Locale.ROOT).endsWith(".xls"))) {
            throw new BusinessException("Chỉ hỗ trợ tệp Excel định dạng .xlsx hoặc .xls.");
        }

        Map<String, Category> categoryByName = new HashMap<>();
        for (Category c : categoryRepository.findAll()) {
            categoryByName.put(c.getName().trim().toLowerCase(Locale.ROOT), c);
        }
        Map<String, Location> locationByName = new HashMap<>();
        for (Location l : locationRepository.findAll()) {
            locationByName.put(l.getName().trim().toLowerCase(Locale.ROOT), l);
        }

        AssetImportResult result = new AssetImportResult();
        DataFormatter formatter = new DataFormatter(Locale.US);

        try (InputStream in = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(in)) {

            Sheet sheet = workbook.getNumberOfSheets() > 0 ? workbook.getSheetAt(0) : null;
            if (sheet == null || sheet.getLastRowNum() < 1) {
                throw new BusinessException("Tệp Excel không có dữ liệu thiết bị để nhập.");
            }

            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (isRowEmpty(row, formatter)) {
                    continue;
                }
                int excelRowNumber = r + 1;
                result.incrementTotal();

                String name = getString(row, 0, formatter);
                String categoryName = getString(row, 1, formatter);
                String locationName = getString(row, 2, formatter);
                String brand = getString(row, 3, formatter);
                String model = getString(row, 4, formatter);
                String serialNumber = getString(row, 5, formatter);
                String fundingSource = getString(row, 8, formatter);
                String conditionRaw = getString(row, 10, formatter);
                String note = getString(row, 11, formatter);

                StringBuilder rowErrors = new StringBuilder();

                if (!StringUtils.hasText(name)) {
                    appendError(rowErrors, "Thiếu tên thiết bị");
                } else if (name.length() > 200) {
                    appendError(rowErrors, "Tên thiết bị quá 200 ký tự");
                }

                Category category = null;
                if (!StringUtils.hasText(categoryName)) {
                    appendError(rowErrors, "Thiếu loại thiết bị");
                } else {
                    category = categoryByName.get(categoryName.toLowerCase(Locale.ROOT));
                    if (category == null) {
                        appendError(rowErrors, "Không tìm thấy loại thiết bị '" + categoryName + "'");
                    }
                }

                Location location = null;
                if (StringUtils.hasText(locationName)) {
                    location = locationByName.get(locationName.toLowerCase(Locale.ROOT));
                    if (location == null) {
                        appendError(rowErrors, "Không tìm thấy vị trí '" + locationName + "'");
                    }
                }

                LocalDate purchaseDate = null;
                try {
                    purchaseDate = parseDate(row.getCell(6), formatter);
                } catch (IllegalArgumentException ex) {
                    appendError(rowErrors, "Ngày mua không hợp lệ (định dạng dd/MM/yyyy)");
                }

                BigDecimal purchasePrice = null;
                try {
                    purchasePrice = parseDecimal(row.getCell(7), formatter);
                    if (purchasePrice != null && purchasePrice.signum() < 0) {
                        appendError(rowErrors, "Nguyên giá không được âm");
                    }
                } catch (IllegalArgumentException ex) {
                    appendError(rowErrors, "Nguyên giá phải là số");
                }

                LocalDate warrantyUntil = null;
                try {
                    warrantyUntil = parseDate(row.getCell(9), formatter);
                } catch (IllegalArgumentException ex) {
                    appendError(rowErrors, "Hạn bảo hành không hợp lệ (định dạng dd/MM/yyyy)");
                }

                if (purchaseDate != null && warrantyUntil != null && warrantyUntil.isBefore(purchaseDate)) {
                    appendError(rowErrors, "Hạn bảo hành nhỏ hơn ngày mua");
                }

                ConditionLevel condition = parseCondition(conditionRaw);
                if (StringUtils.hasText(conditionRaw) && condition == null) {
                    appendError(rowErrors, "Tình trạng '" + conditionRaw + "' không hợp lệ (dùng GOOD/FAIR/POOR/DAMAGED)");
                }

                if (rowErrors.length() > 0) {
                    result.recordError(excelRowNumber, name, rowErrors.toString());
                    continue;
                }

                AssetForm form = new AssetForm();
                form.setName(name);
                form.setCategoryId(category.getId());
                form.setLocationId(location != null ? location.getId() : null);
                form.setBrand(brand);
                form.setModel(model);
                form.setSerialNumber(serialNumber);
                form.setPurchaseDate(purchaseDate);
                form.setPurchasePrice(purchasePrice);
                form.setFundingSource(fundingSource);
                form.setWarrantyUntil(warrantyUntil);
                form.setConditionLevel(condition != null ? condition : ConditionLevel.GOOD);
                form.setNote(note);

                try {
                    Asset created = assetService.createImportedAsset(form);
                    result.recordSuccess(created.getAssetCode());
                } catch (Exception ex) {
                    result.recordError(excelRowNumber, name, "Lỗi lưu dữ liệu: " + ex.getMessage());
                }
            }

            if (result.getSuccessCount() > 0) {
                auditLogService.log("IMPORT_ASSETS", "ASSET", null,
                        "Nhập Excel: thành công " + result.getSuccessCount() + "/" + result.getTotalRows()
                                + " dòng (lỗi " + result.getErrorCount() + " dòng) từ tệp " + filename);
            }
            return result;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to read Excel import file {}", filename, ex);
            throw new BusinessException("Không thể đọc tệp Excel. Vui lòng kiểm tra đúng định dạng .xlsx theo tệp mẫu.");
        }
    }

    private boolean isRowEmpty(Row row, DataFormatter formatter) {
        if (row == null) {
            return true;
        }
        for (int c = 0; c < HEADERS.length; c++) {
            String value = getString(row, c, formatter);
            if (StringUtils.hasText(value)) {
                return false;
            }
        }
        return true;
    }

    private String getString(Row row, int colIdx, DataFormatter formatter) {
        Cell cell = row.getCell(colIdx);
        if (cell == null) {
            return null;
        }
        String text = formatter.formatCellValue(cell);
        return StringUtils.hasText(text) ? text.trim() : null;
    }

    private LocalDate parseDate(Cell cell, DataFormatter formatter) {
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getDateCellValue().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        }
        String text = formatter.formatCellValue(cell).trim();
        if (text.isEmpty()) {
            return null;
        }
        for (DateTimeFormatter fmt : DATE_FORMATS) {
            try {
                return LocalDate.parse(text, fmt);
            } catch (DateTimeParseException ignored) {
                // try next format
            }
        }
        throw new IllegalArgumentException("Invalid date: " + text);
    }

    private BigDecimal parseDecimal(Cell cell, DataFormatter formatter) {
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            return BigDecimal.valueOf(cell.getNumericCellValue());
        }
        String text = formatter.formatCellValue(cell).trim();
        if (text.isEmpty()) {
            return null;
        }
        String normalized = text.replace(",", "").replace(" ", "").replace("VNĐ", "").replace("VND", "");
        try {
            return new BigDecimal(normalized);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid number: " + text);
        }
    }

    private ConditionLevel parseCondition(String raw) {
        if (!StringUtils.hasText(raw)) {
            return ConditionLevel.GOOD;
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        for (ConditionLevel level : ConditionLevel.values()) {
            if (level.name().equals(upper) || level.getLabel().equalsIgnoreCase(raw.trim())) {
                return level;
            }
        }
        return null;
    }

    private void appendError(StringBuilder sb, String message) {
        if (sb.length() > 0) {
            sb.append("; ");
        }
        sb.append(message);
    }
}
