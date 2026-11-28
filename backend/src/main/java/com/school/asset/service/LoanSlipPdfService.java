// backend/src/main/java/com/school/asset/service/LoanSlipPdfService.java
package com.school.asset.service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.school.asset.config.AppProperties;
import com.school.asset.entity.Asset;
import com.school.asset.entity.DamageReport;
import com.school.asset.entity.Loan;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.exception.BusinessException;
import com.school.asset.util.AppConstants;
import com.school.asset.util.PdfFontHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Generates official Vietnamese A4 PDF slips for a {@link Loan}:
 * issuance handover slip and return / damage confirmation report.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoanSlipPdfService {

    private final AppProperties appProperties;
    private final FileStorageService fileStorageService;

    public byte[] generateLoanSlip(Loan loan) {
        Asset asset = loan.getAsset();
        User borrower = loan.getBorrower();
        User issuer = loan.getIssuedBy();

        Color dark = new Color(15, 23, 42);
        Color muted = new Color(71, 85, 105);
        Color border = new Color(203, 213, 225);
        Color headerBg = new Color(241, 245, 249);

        Font schoolFont = PdfFontHelper.bold(11f, dark);
        Font mottoFont = PdfFontHelper.bold(10.5f, dark);
        Font subMottoFont = PdfFontHelper.italic(9.5f, muted);
        Font titleFont = PdfFontHelper.bold(15f, dark);
        Font sectionFont = PdfFontHelper.bold(10.5f, dark);
        Font labelFont = PdfFontHelper.bold(9.5f, muted);
        Font valueFont = PdfFontHelper.regular(9.5f, dark);
        Font smallItalic = PdfFontHelper.italic(9f, muted);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 42, 42, 40, 40);

        try {
            PdfWriter.getInstance(doc, out);
            doc.open();

            // Official Vietnamese 2-column header
            PdfPTable header = new PdfPTable(new float[]{0.48f, 0.52f});
            header.setWidthPercentage(100f);

            PdfPCell leftHeader = new PdfPCell();
            leftHeader.setBorder(Rectangle.NO_BORDER);
            Paragraph pSchool = new Paragraph(appProperties.getSchoolName().toUpperCase(), schoolFont);
            pSchool.setAlignment(Element.ALIGN_CENTER);
            leftHeader.addElement(pSchool);
            Paragraph pDept = new Paragraph("TỔ THIẾT BỊ - CƠ SỞ VẬT CHẤT", subMottoFont);
            pDept.setAlignment(Element.ALIGN_CENTER);
            leftHeader.addElement(pDept);
            Paragraph pCode = new Paragraph("Số phiếu: PM-" + String.format("%06d", loan.getId()), smallItalic);
            pCode.setAlignment(Element.ALIGN_CENTER);
            pCode.setSpacingBefore(4f);
            leftHeader.addElement(pCode);
            header.addCell(leftHeader);

            PdfPCell rightHeader = new PdfPCell();
            rightHeader.setBorder(Rectangle.NO_BORDER);
            Paragraph pCountry = new Paragraph("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM", mottoFont);
            pCountry.setAlignment(Element.ALIGN_CENTER);
            rightHeader.addElement(pCountry);
            Paragraph pIndependence = new Paragraph("Độc lập - Tự do - Hạnh phúc", subMottoFont);
            pIndependence.setAlignment(Element.ALIGN_CENTER);
            rightHeader.addElement(pIndependence);
            Paragraph pDate = new Paragraph("Ngày cấp: " + loan.getIssuedAt().format(AppConstants.DATE_FORMATTER), smallItalic);
            pDate.setAlignment(Element.ALIGN_CENTER);
            pDate.setSpacingBefore(4f);
            rightHeader.addElement(pDate);
            header.addCell(rightHeader);

            doc.add(header);

            // Title
            Paragraph title = new Paragraph("PHIẾU CẤP PHÁT / BÀN GIAO THIẾT BỊ", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingBefore(18f);
            title.setSpacingAfter(14f);
            doc.add(title);

            // Parties Table
            Paragraph sec1 = new Paragraph("1. Thông tin giao nhận", sectionFont);
            sec1.setSpacingAfter(6f);
            doc.add(sec1);

            PdfPTable partyTable = new PdfPTable(new float[]{0.24f, 0.26f, 0.24f, 0.26f});
            partyTable.setWidthPercentage(100f);
            partyTable.setSpacingAfter(14f);

            addInfoCell(partyTable, "Người giao:", labelFont, headerBg, border);
            addInfoCell(partyTable, issuer.getFullName(), valueFont, Color.WHITE, border);
            addInfoCell(partyTable, "Người nhận:", labelFont, headerBg, border);
            addInfoCell(partyTable, borrower.getFullName(), valueFont, Color.WHITE, border);

            addInfoCell(partyTable, "Tài khoản giao:", labelFont, headerBg, border);
            addInfoCell(partyTable, issuer.getUsername(), valueFont, Color.WHITE, border);
            addInfoCell(partyTable, "Tổ / Phòng ban:", labelFont, headerBg, border);
            addInfoCell(partyTable, borrower.getDepartment() != null ? borrower.getDepartment().getName() : "-", valueFont, Color.WHITE, border);

            addInfoCell(partyTable, "Thời gian cấp:", labelFont, headerBg, border);
            addInfoCell(partyTable, loan.getIssuedAt().format(AppConstants.DATETIME_FORMATTER), valueFont, Color.WHITE, border);
            addInfoCell(partyTable, "Hạn trả dự kiến:", labelFont, headerBg, border);
            addInfoCell(partyTable, loan.getDueDate().format(AppConstants.DATE_FORMATTER), PdfFontHelper.bold(9.5f, dark), Color.WHITE, border);

            addInfoCell(partyTable, "Điện thoại nhận:", labelFont, headerBg, border);
            addInfoCell(partyTable, borrower.getPhone() != null ? borrower.getPhone() : "-", valueFont, Color.WHITE, border);
            addInfoCell(partyTable, "Mục đích mượn:", labelFont, headerBg, border);
            addInfoCell(partyTable, loan.getPurpose() != null ? loan.getPurpose() : "-", valueFont, Color.WHITE, border);

            doc.add(partyTable);

            // Asset Details Table
            Paragraph sec2 = new Paragraph("2. Thông tin thiết bị bàn giao", sectionFont);
            sec2.setSpacingAfter(6f);
            doc.add(sec2);

            PdfPTable assetTable = new PdfPTable(new float[]{0.18f, 0.30f, 0.18f, 0.18f, 0.16f});
            assetTable.setWidthPercentage(100f);
            assetTable.setSpacingAfter(14f);

            for (String h : new String[]{"Mã thiết bị", "Tên thiết bị", "Loại thiết bị", "Hãng / Serial", "Tình trạng giao"}) {
                PdfPCell c = new PdfPCell(new Phrase(h, labelFont));
                c.setBackgroundColor(headerBg);
                c.setBorderColor(border);
                c.setPadding(6f);
                assetTable.addCell(c);
            }

            String brandSerial = (asset.getBrand() != null ? asset.getBrand() : "-")
                    + (asset.getSerialNumber() != null ? "\nSN: " + asset.getSerialNumber() : "");
            addInfoCell(assetTable, asset.getAssetCode(), PdfFontHelper.bold(9.5f, dark), Color.WHITE, border);
            addInfoCell(assetTable, asset.getName(), valueFont, Color.WHITE, border);
            addInfoCell(assetTable, asset.getCategory().getName(), valueFont, Color.WHITE, border);
            addInfoCell(assetTable, brandSerial, valueFont, Color.WHITE, border);
            addInfoCell(assetTable, loan.getConditionOnIssue().getLabel(), valueFont, Color.WHITE, border);

            doc.add(assetTable);

            // Return info block (if already returned)
            if (loan.getReturnedAt() != null) {
                Paragraph secReturn = new Paragraph("3. Xác nhận đã thu hồi thiết bị", sectionFont);
                secReturn.setSpacingAfter(6f);
                doc.add(secReturn);

                PdfPTable retTable = new PdfPTable(new float[]{0.25f, 0.25f, 0.25f, 0.25f});
                retTable.setWidthPercentage(100f);
                retTable.setSpacingAfter(14f);

                addInfoCell(retTable, "Ngày nhận trả:", labelFont, headerBg, border);
                addInfoCell(retTable, loan.getReturnedAt().format(AppConstants.DATETIME_FORMATTER), valueFont, Color.WHITE, border);
                addInfoCell(retTable, "Người nhận lại:", labelFont, headerBg, border);
                addInfoCell(retTable, loan.getReceivedBy() != null ? loan.getReceivedBy().getFullName() : "-", valueFont, Color.WHITE, border);

                addInfoCell(retTable, "Tình trạng lúc trả:", labelFont, headerBg, border);
                addInfoCell(retTable, loan.getConditionOnReturn() != null ? loan.getConditionOnReturn().getLabel() : "-", valueFont, Color.WHITE, border);
                addInfoCell(retTable, "Số ngày trả trễ:", labelFont, headerBg, border);
                addInfoCell(retTable, loan.isLateReturn() ? loan.getLateDays() + " ngày" : "Đúng hạn", valueFont, Color.WHITE, border);

                doc.add(retTable);
            }

            // Commitment note
            Paragraph commitment = new Paragraph(
                    "Cam kết: Người nhận có trách nhiệm bảo quản, sử dụng thiết bị đúng mục đích, "
                            + "hoàn trả đúng hạn và thông báo ngay cho Tổ Thiết bị khi có sự cố hoặc hư hỏng phát sinh.",
                    smallItalic);
            commitment.setSpacingBefore(6f);
            commitment.setSpacingAfter(26f);
            doc.add(commitment);

            // Signatures
            PdfPTable sigTable = new PdfPTable(2);
            sigTable.setWidthPercentage(100f);

            addSignatureCell(sigTable, "BÊN GIAO THIẾT BỊ", "(Ký và ghi rõ họ tên)", issuer.getFullName(), sectionFont, smallItalic, valueFont);
            addSignatureCell(sigTable, "BÊN NHẬN THIẾT BỊ", "(Ký và ghi rõ họ tên)", borrower.getFullName(), sectionFont, smallItalic, valueFont);

            doc.add(sigTable);
        } catch (DocumentException ex) {
            log.error("Failed to generate loan slip PDF for loan {}", loan.getId(), ex);
            throw new BusinessException("Không thể tạo phiếu cấp phát PDF.");
        } finally {
            doc.close();
        }

        return out.toByteArray();
    }

    /**
     * Generates an official Vietnamese A4 Return & Damage Confirmation Report (Biên bản thu hồi / xác nhận hư hỏng),
     * comparing issue vs. return condition, embedding return photo evidence when available, and adding a 3-party
     * signature block (Borrower, Equipment Manager, School Leadership) when damaged.
     */
    public byte[] generateReturnReport(Loan loan, DamageReport damageReport) {
        Asset asset = loan.getAsset();
        User borrower = loan.getBorrower();
        User receiver = loan.getReceivedBy() != null ? loan.getReceivedBy() : loan.getIssuedBy();
        boolean damaged = loan.getConditionOnReturn() == ConditionLevel.DAMAGED;

        Color dark = new Color(15, 23, 42);
        Color muted = new Color(71, 85, 105);
        Color danger = new Color(185, 28, 28);
        Color border = new Color(203, 213, 225);
        Color headerBg = new Color(241, 245, 249);
        Color dangerBg = new Color(254, 242, 242);

        Font schoolFont = PdfFontHelper.bold(11f, dark);
        Font mottoFont = PdfFontHelper.bold(10.5f, dark);
        Font subMottoFont = PdfFontHelper.italic(9.5f, muted);
        Font titleFont = PdfFontHelper.bold(14.5f, damaged ? danger : dark);
        Font sectionFont = PdfFontHelper.bold(10.5f, dark);
        Font labelFont = PdfFontHelper.bold(9.5f, muted);
        Font valueFont = PdfFontHelper.regular(9.5f, dark);
        Font boldValueFont = PdfFontHelper.bold(9.5f, dark);
        Font dangerBoldFont = PdfFontHelper.bold(9.5f, danger);
        Font smallItalic = PdfFontHelper.italic(9f, muted);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 42, 42, 38, 38);

        try {
            PdfWriter.getInstance(doc, out);
            doc.open();

            // Official 2-column administrative header
            PdfPTable header = new PdfPTable(new float[]{0.48f, 0.52f});
            header.setWidthPercentage(100f);

            PdfPCell leftHeader = new PdfPCell();
            leftHeader.setBorder(Rectangle.NO_BORDER);
            Paragraph pSchool = new Paragraph(appProperties.getSchoolName().toUpperCase(), schoolFont);
            pSchool.setAlignment(Element.ALIGN_CENTER);
            leftHeader.addElement(pSchool);
            Paragraph pDept = new Paragraph("TỔ THIẾT BỊ - CƠ SỞ VẬT CHẤT", subMottoFont);
            pDept.setAlignment(Element.ALIGN_CENTER);
            leftHeader.addElement(pDept);
            Paragraph pCode = new Paragraph("Số biên bản: BBNT-" + String.format("%06d", loan.getId()), smallItalic);
            pCode.setAlignment(Element.ALIGN_CENTER);
            pCode.setSpacingBefore(4f);
            leftHeader.addElement(pCode);
            header.addCell(leftHeader);

            PdfPCell rightHeader = new PdfPCell();
            rightHeader.setBorder(Rectangle.NO_BORDER);
            Paragraph pCountry = new Paragraph("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM", mottoFont);
            pCountry.setAlignment(Element.ALIGN_CENTER);
            rightHeader.addElement(pCountry);
            Paragraph pIndependence = new Paragraph("Độc lập - Tự do - Hạnh phúc", subMottoFont);
            pIndependence.setAlignment(Element.ALIGN_CENTER);
            rightHeader.addElement(pIndependence);
            String returnDateStr = loan.getReturnedAt() != null
                    ? loan.getReturnedAt().format(AppConstants.DATE_FORMATTER)
                    : AppConstants.today().format(AppConstants.DATE_FORMATTER);
            Paragraph pDate = new Paragraph("Ngày lập biên bản: " + returnDateStr, smallItalic);
            pDate.setAlignment(Element.ALIGN_CENTER);
            pDate.setSpacingBefore(4f);
            rightHeader.addElement(pDate);
            header.addCell(rightHeader);

            doc.add(header);

            // Title
            String titleText = damaged
                    ? "BIÊN BẢN THU HỒI & XÁC NHẬN HƯ HỎNG THIẾT BỊ"
                    : "BIÊN BẢN THU HỒI / BÀN GIAO LẠI THIẾT BỊ";
            Paragraph title = new Paragraph(titleText, titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingBefore(16f);
            title.setSpacingAfter(12f);
            doc.add(title);

            // Section 1: Parties & Loan Timeline
            Paragraph sec1 = new Paragraph("1. Thông tin các bên bàn giao & thời gian thu hồi", sectionFont);
            sec1.setSpacingAfter(6f);
            doc.add(sec1);

            PdfPTable partyTable = new PdfPTable(new float[]{0.23f, 0.27f, 0.23f, 0.27f});
            partyTable.setWidthPercentage(100f);
            partyTable.setSpacingAfter(12f);

            addInfoCell(partyTable, "Người trả thiết bị:", labelFont, headerBg, border);
            addInfoCell(partyTable, borrower.getFullName(), boldValueFont, Color.WHITE, border);
            addInfoCell(partyTable, "Tổ / Phòng ban:", labelFont, headerBg, border);
            addInfoCell(partyTable, borrower.getDepartment() != null ? borrower.getDepartment().getName() : "-", valueFont, Color.WHITE, border);

            addInfoCell(partyTable, "Cán bộ nhận lại:", labelFont, headerBg, border);
            addInfoCell(partyTable, receiver != null ? receiver.getFullName() : "-", valueFont, Color.WHITE, border);
            addInfoCell(partyTable, "Số phiếu mượn:", labelFont, headerBg, border);
            addInfoCell(partyTable, "PM-" + String.format("%06d", loan.getId()), valueFont, Color.WHITE, border);

            addInfoCell(partyTable, "Ngày cấp phát:", labelFont, headerBg, border);
            addInfoCell(partyTable, loan.getIssuedAt().format(AppConstants.DATETIME_FORMATTER), valueFont, Color.WHITE, border);
            addInfoCell(partyTable, "Hạn trả dự kiến:", labelFont, headerBg, border);
            addInfoCell(partyTable, loan.getDueDate().format(AppConstants.DATE_FORMATTER), valueFont, Color.WHITE, border);

            addInfoCell(partyTable, "Thời điểm thu hồi:", labelFont, headerBg, border);
            addInfoCell(partyTable, loan.getReturnedAt() != null ? loan.getReturnedAt().format(AppConstants.DATETIME_FORMATTER) : "-", boldValueFont, Color.WHITE, border);
            addInfoCell(partyTable, "Tình hình đúng hạn:", labelFont, headerBg, border);
            addInfoCell(partyTable,
                    loan.isLateReturn() ? "Trả trễ " + loan.getLateDays() + " ngày" : "Đúng hạn",
                    loan.isLateReturn() ? dangerBoldFont : valueFont,
                    Color.WHITE, border);

            doc.add(partyTable);

            // Section 2: Asset Condition Comparison
            Paragraph sec2 = new Paragraph("2. Đối chiếu tình trạng thiết bị lúc giao và lúc thu hồi", sectionFont);
            sec2.setSpacingAfter(6f);
            doc.add(sec2);

            PdfPTable assetTable = new PdfPTable(new float[]{0.16f, 0.28f, 0.20f, 0.18f, 0.18f});
            assetTable.setWidthPercentage(100f);
            assetTable.setSpacingAfter(12f);

            for (String h : new String[]{"Mã thiết bị", "Tên thiết bị", "Loại / Serial", "Tình trạng lúc giao", "Tình trạng lúc trả"}) {
                PdfPCell c = new PdfPCell(new Phrase(h, labelFont));
                c.setBackgroundColor(headerBg);
                c.setBorderColor(border);
                c.setPadding(6f);
                assetTable.addCell(c);
            }

            String catSerial = (asset.getCategory() != null ? asset.getCategory().getName() : "-")
                    + (asset.getSerialNumber() != null ? "\nSN: " + asset.getSerialNumber() : "");
            addInfoCell(assetTable, asset.getAssetCode(), boldValueFont, Color.WHITE, border);
            addInfoCell(assetTable, asset.getName(), valueFont, Color.WHITE, border);
            addInfoCell(assetTable, catSerial, valueFont, Color.WHITE, border);
            addInfoCell(assetTable, loan.getConditionOnIssue().getLabel(), valueFont, Color.WHITE, border);
            addInfoCell(assetTable,
                    loan.getConditionOnReturn() != null ? loan.getConditionOnReturn().getLabel() : "-",
                    damaged ? dangerBoldFont : boldValueFont,
                    damaged ? dangerBg : Color.WHITE,
                    border);

            doc.add(assetTable);

            // Section 3: Return Notes, Linked Damage Report & Handling Direction
            Paragraph sec3 = new Paragraph(
                    damaged ? "3. Ghi nhận hư hỏng & phương án xử lý đề xuất" : "3. Ghi chú khi thu hồi thiết bị",
                    sectionFont);
            sec3.setSpacingAfter(6f);
            doc.add(sec3);

            PdfPTable detailTable = new PdfPTable(new float[]{0.28f, 0.72f});
            detailTable.setWidthPercentage(100f);
            detailTable.setSpacingAfter(12f);

            addInfoCell(detailTable, "Ghi chú / Mô tả hiện trạng:", labelFont, headerBg, border);
            addInfoCell(detailTable, loan.getReturnNote() != null ? loan.getReturnNote() : "Không có ghi chú phát sinh.", valueFont, Color.WHITE, border);

            String warrantyText = asset.getWarrantyUntil() == null
                    ? "Không có thông tin bảo hành"
                    : (asset.isUnderWarranty(AppConstants.today())
                            ? "Còn bảo hành đến " + asset.getWarrantyUntil().format(AppConstants.DATE_FORMATTER) + " (ưu tiên bảo hành chính hãng)"
                            : "Đã hết bảo hành (" + asset.getWarrantyUntil().format(AppConstants.DATE_FORMATTER) + ")");
            addInfoCell(detailTable, "Thông tin bảo hành:", labelFont, headerBg, border);
            addInfoCell(detailTable, warrantyText, valueFont, Color.WHITE, border);

            if (damageReport != null) {
                addInfoCell(detailTable, "Phiếu báo hỏng liên kết:", labelFont, headerBg, border);
                addInfoCell(detailTable,
                        "#BH-" + damageReport.getId() + " · Mức độ: " + damageReport.getSeverity().getLabel()
                                + " · Trạng thái: " + damageReport.getStatus().getLabel(),
                        dangerBoldFont, dangerBg, border);

                addInfoCell(detailTable, "Chi tiết báo hỏng:", labelFont, headerBg, border);
                addInfoCell(detailTable, damageReport.getDescription(), valueFont, Color.WHITE, border);
            }

            addInfoCell(detailTable, "Trạng thái thiết bị sau thu hồi:", labelFont, headerBg, border);
            addInfoCell(detailTable, asset.getStatus().getLabel(), damaged ? dangerBoldFont : boldValueFont, Color.WHITE, border);

            doc.add(detailTable);

            // Optional Return Photo Evidence (JPG/PNG)
            embedReturnImageIfSupported(doc, loan.getReturnImageUrl(), smallItalic);

            // Confirmation statement
            String statement = damaged
                    ? "Xác nhận: Hai bên thống nhất ghi nhận hiện trạng hư hỏng như trên. Thiết bị đã được khóa trạng thái Hỏng để phục vụ kiểm tra kỹ thuật, sửa chữa/bảo hành hoặc trình Ban giám hiệu xem xét xử lý theo quy chế quản lý tài sản của nhà trường."
                    : "Xác nhận: Thiết bị và các phụ kiện đi kèm đã được thu hồi đầy đủ theo đúng hiện trạng nêu trên.";
            Paragraph confirmP = new Paragraph(statement, smallItalic);
            confirmP.setSpacingBefore(6f);
            confirmP.setSpacingAfter(22f);
            doc.add(confirmP);

            // Signature Block (3 columns when damaged, 2 columns when normal)
            if (damaged) {
                PdfPTable sigTable = new PdfPTable(3);
                sigTable.setWidthPercentage(100f);
                addSignatureCell(sigTable, "NGƯỜI TRẢ THIẾT BỊ", "(Ký và ghi rõ họ tên)", borrower.getFullName(), sectionFont, smallItalic, valueFont);
                addSignatureCell(sigTable, "CÁN BỘ THIẾT BỊ", "(Ký và ghi rõ họ tên)", receiver != null ? receiver.getFullName() : "", sectionFont, smallItalic, valueFont);
                addSignatureCell(sigTable, "BAN GIÁM HIỆU", "(Xác nhận / Chỉ đạo xử lý)", "", sectionFont, smallItalic, valueFont);
                doc.add(sigTable);
            } else {
                PdfPTable sigTable = new PdfPTable(2);
                sigTable.setWidthPercentage(100f);
                addSignatureCell(sigTable, "NGƯỜI TRẢ THIẾT BỊ", "(Ký và ghi rõ họ tên)", borrower.getFullName(), sectionFont, smallItalic, valueFont);
                addSignatureCell(sigTable, "CÁN BỘ NHẬN LẠI", "(Ký và ghi rõ họ tên)", receiver != null ? receiver.getFullName() : "", sectionFont, smallItalic, valueFont);
                doc.add(sigTable);
            }
        } catch (DocumentException ex) {
            log.error("Failed to generate return report PDF for loan {}", loan.getId(), ex);
            throw new BusinessException("Không thể tạo biên bản thu hồi thiết bị PDF.");
        } finally {
            doc.close();
        }

        return out.toByteArray();
    }

    private void embedReturnImageIfSupported(Document doc, String returnImageUrl, Font captionFont) {
        if (returnImageUrl == null || fileStorageService == null) {
            return;
        }
        String lower = returnImageUrl.toLowerCase();
        if (!lower.endsWith(".jpg") && !lower.endsWith(".jpeg") && !lower.endsWith(".png")) {
            return;
        }
        Optional<Path> pathOpt = fileStorageService.resolveExistingPath(returnImageUrl);
        if (pathOpt.isEmpty()) {
            return;
        }
        try {
            byte[] bytes = Files.readAllBytes(pathOpt.get());
            Image img = Image.getInstance(bytes);
            img.scaleToFit(240f, 150f);
            img.setAlignment(Element.ALIGN_CENTER);
            doc.add(img);

            Paragraph caption = new Paragraph("Ảnh chụp hiện trạng thiết bị tại thời điểm thu hồi", captionFont);
            caption.setAlignment(Element.ALIGN_CENTER);
            caption.setSpacingBefore(3f);
            caption.setSpacingAfter(8f);
            doc.add(caption);
        } catch (Exception ex) {
            log.warn("Could not embed return photo {} into PDF: {}", returnImageUrl, ex.getMessage());
        }
    }

    private void addInfoCell(PdfPTable table, String text, Font font, Color bg, Color border) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "-", font));
        cell.setBackgroundColor(bg);
        cell.setBorderColor(border);
        cell.setPadding(6f);
        table.addCell(cell);
    }

    private void addSignatureCell(PdfPTable table, String heading, String hint, String fullName,
                                  Font headingFont, Font hintFont, Font nameFont) {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);

        Paragraph p1 = new Paragraph(heading, headingFont);
        p1.setAlignment(Element.ALIGN_CENTER);
        cell.addElement(p1);

        Paragraph p2 = new Paragraph(hint, hintFont);
        p2.setAlignment(Element.ALIGN_CENTER);
        p2.setSpacingAfter(52f);
        cell.addElement(p2);

        Paragraph p3 = new Paragraph(fullName, nameFont);
        p3.setAlignment(Element.ALIGN_CENTER);
        cell.addElement(p3);

        table.addCell(cell);
    }
}
