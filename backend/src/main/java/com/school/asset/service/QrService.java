// backend/src/main/java/com/school/asset/service/QrService.java
package com.school.asset.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.school.asset.config.AppProperties;
import com.school.asset.dto.QrPrintRequest;
import com.school.asset.entity.Asset;
import com.school.asset.exception.BusinessException;
import com.school.asset.util.PdfFontHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Generates QR code PNG images (with asset code label) using ZXing
 * and batch printable A4 PDF label grids using OpenPDF.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QrService {

    private static final float POINTS_PER_MM = 72f / 25.4f;

    private final AppProperties appProperties;

    /**
     * Builds the canonical QR payload URL: {@code https://{host}/scan/{qr_token}}.
     */
    public String buildScanUrl(Asset asset) {
        String baseUrl = appProperties.getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "http://localhost:8080";
        }
        String normalizedBase = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return normalizedBase + "/scan/" + asset.getQrToken();
    }

    /**
     * Renders a QR code PNG with a crisp bottom label displaying {@code asset.assetCode}.
     */
    public byte[] generateQrPngWithLabel(Asset asset, Integer requestedSize) {
        int defaultSize = appProperties.getQr().getDefaultSize();
        int maxSize = appProperties.getQr().getMaxSize();
        int qrSize = requestedSize == null ? defaultSize : Math.max(120, Math.min(maxSize, requestedSize));

        BufferedImage qrImage = renderQrBufferedImage(buildScanUrl(asset), qrSize);
        int padding = Math.max(10, qrSize / 20);
        int labelHeight = Math.max(28, qrSize / 7);
        int totalWidth = qrSize + padding * 2;
        int totalHeight = qrSize + padding * 2 + labelHeight;

        BufferedImage canvas = new BufferedImage(totalWidth, totalHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            // White background + subtle border
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, totalWidth, totalHeight);
            g.setColor(new Color(226, 232, 240));
            g.drawRect(0, 0, totalWidth - 1, totalHeight - 1);

            // QR bitmap
            g.drawImage(qrImage, padding, padding, null);

            // Asset code centered below QR
            int fontSize = Math.max(13, qrSize / 14);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, fontSize));
            g.setColor(new Color(15, 23, 42));
            String label = asset.getAssetCode();
            FontMetrics fm = g.getFontMetrics();
            int textX = (totalWidth - fm.stringWidth(label)) / 2;
            int textY = padding + qrSize + ((labelHeight - fm.getHeight()) / 2) + fm.getAscent();
            g.drawString(label, Math.max(4, textX), textY);
        } finally {
            g.dispose();
        }

        return encodePng(canvas);
    }

    /**
     * Generates an A4 PDF containing a configurable grid of cuttable QR labels
     * (each label includes QR code, asset code, short asset name, and optional school name).
     */
    public byte[] generateBatchQrPdf(List<Asset> assets, QrPrintRequest request) {
        if (assets == null || assets.isEmpty()) {
            throw new BusinessException("Vui lòng chọn ít nhất một thiết bị để in tem QR.");
        }

        int cols = request.resolvedColumns();
        int rows = request.resolvedRows();
        float marginPt = request.resolvedMarginMm() * POINTS_PER_MM;
        float gapPt = request.resolvedGapMm() * POINTS_PER_MM;
        boolean includeSchoolName = request.isIncludeSchoolName();

        Rectangle pageSize = PageSize.A4;
        float usableWidth = pageSize.getWidth() - (marginPt * 2f);
        float usableHeight = pageSize.getHeight() - (marginPt * 2f);
        float cellWidth = usableWidth / cols;
        float cellHeight = usableHeight / rows;

        com.lowagie.text.Font codeFont = PdfFontHelper.bold(resolveCodeFontSize(cols, rows), new Color(15, 23, 42));
        com.lowagie.text.Font nameFont = PdfFontHelper.regular(resolveBodyFontSize(cols, rows), new Color(51, 65, 85));
        com.lowagie.text.Font schoolFont = PdfFontHelper.regular(resolveSchoolFontSize(cols, rows), new Color(100, 116, 139));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(pageSize, marginPt, marginPt, marginPt, marginPt);

        try {
            PdfWriter.getInstance(document, out);
            document.open();

            int labelsPerPage = cols * rows;
            int totalPages = (int) Math.ceil((double) assets.size() / labelsPerPage);

            for (int page = 0; page < totalPages; page++) {
                if (page > 0) {
                    document.newPage();
                }

                PdfPTable grid = new PdfPTable(cols);
                grid.setWidthPercentage(100f);
                grid.setSpacingBefore(0f);
                grid.setSpacingAfter(0f);

                int startIdx = page * labelsPerPage;
                for (int slot = 0; slot < labelsPerPage; slot++) {
                    int idx = startIdx + slot;
                    if (idx < assets.size()) {
                        Asset asset = assets.get(idx);
                        grid.addCell(buildLabelCell(
                                asset, cellWidth, cellHeight, gapPt,
                                includeSchoolName, codeFont, nameFont, schoolFont));
                    } else {
                        grid.addCell(buildEmptyCell(cellHeight));
                    }
                }
                document.add(grid);
            }
        } catch (DocumentException ex) {
            log.error("Failed to generate batch QR PDF", ex);
            throw new BusinessException("Không thể tạo tệp PDF tem QR. Vui lòng thử lại.");
        } finally {
            document.close();
        }

        return out.toByteArray();
    }

    private PdfPCell buildLabelCell(Asset asset,
                                    float cellWidth,
                                    float cellHeight,
                                    float gapPt,
                                    boolean includeSchoolName,
                                    com.lowagie.text.Font codeFont,
                                    com.lowagie.text.Font nameFont,
                                    com.lowagie.text.Font schoolFont) throws DocumentException {
        PdfPCell outer = new PdfPCell();
        outer.setFixedHeight(cellHeight);
        outer.setPadding(Math.max(2f, gapPt / 2f));
        outer.setBorder(Rectangle.NO_BORDER);

        boolean horizontalLayout = cellWidth >= cellHeight * 1.15f;
        float innerWidth = Math.max(40f, cellWidth - gapPt);
        float innerHeight = Math.max(40f, cellHeight - gapPt);

        PdfPTable card = horizontalLayout ? new PdfPTable(new float[]{0.38f, 0.62f}) : new PdfPTable(1);
        card.setWidthPercentage(100f);

        float qrDisplayPt = horizontalLayout
                ? Math.min(innerHeight - 10f, innerWidth * 0.36f)
                : Math.min(innerWidth - 14f, innerHeight * 0.56f);
        qrDisplayPt = Math.max(30f, qrDisplayPt);

        byte[] qrPng = encodePng(renderQrBufferedImage(buildScanUrl(asset), 260));
        Image qrPdfImage;
        try {
            qrPdfImage = Image.getInstance(qrPng);
        } catch (IOException ex) {
            throw new BusinessException("Không thể nhúng ảnh QR vào PDF.", ex);
        }
        qrPdfImage.scaleToFit(qrDisplayPt, qrDisplayPt);
        qrPdfImage.setAlignment(Element.ALIGN_CENTER);

        if (horizontalLayout) {
            PdfPCell qrCell = new PdfPCell(qrPdfImage, false);
            qrCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            qrCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            qrCell.setFixedHeight(innerHeight);
            qrCell.setPadding(4f);
            qrCell.setBorderColor(new Color(203, 213, 225));
            qrCell.setBorderWidthTop(0.6f);
            qrCell.setBorderWidthBottom(0.6f);
            qrCell.setBorderWidthLeft(0.6f);
            qrCell.setBorderWidthRight(0f);
            card.addCell(qrCell);

            PdfPCell textCell = new PdfPCell();
            textCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            textCell.setFixedHeight(innerHeight);
            textCell.setPaddingTop(4f);
            textCell.setPaddingBottom(4f);
            textCell.setPaddingLeft(2f);
            textCell.setPaddingRight(5f);
            textCell.setBorderColor(new Color(203, 213, 225));
            textCell.setBorderWidthTop(0.6f);
            textCell.setBorderWidthBottom(0.6f);
            textCell.setBorderWidthLeft(0f);
            textCell.setBorderWidthRight(0.6f);

            if (includeSchoolName) {
                Paragraph pSchool = new Paragraph(truncate(appProperties.getSchoolName(), 34), schoolFont);
                pSchool.setLeading(schoolFont.getSize() + 2f);
                pSchool.setSpacingAfter(2f);
                textCell.addElement(pSchool);
            }

            Paragraph pCode = new Paragraph(asset.getAssetCode(), codeFont);
            pCode.setLeading(codeFont.getSize() + 2f);
            pCode.setSpacingAfter(2f);
            textCell.addElement(pCode);

            Paragraph pName = new Paragraph(truncate(asset.getName(), 44), nameFont);
            pName.setLeading(nameFont.getSize() + 2f);
            textCell.addElement(pName);

            card.addCell(textCell);
        } else {
            PdfPCell stackCell = new PdfPCell();
            stackCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            stackCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            stackCell.setFixedHeight(innerHeight);
            stackCell.setPadding(4f);
            stackCell.setBorderColor(new Color(203, 213, 225));
            stackCell.setBorderWidth(0.6f);

            if (includeSchoolName) {
                Paragraph pSchool = new Paragraph(truncate(appProperties.getSchoolName(), 26), schoolFont);
                pSchool.setAlignment(Element.ALIGN_CENTER);
                pSchool.setLeading(schoolFont.getSize() + 1.5f);
                pSchool.setSpacingAfter(2f);
                stackCell.addElement(pSchool);
            }

            stackCell.addElement(qrPdfImage);

            Paragraph pCode = new Paragraph(asset.getAssetCode(), codeFont);
            pCode.setAlignment(Element.ALIGN_CENTER);
            pCode.setLeading(codeFont.getSize() + 2f);
            pCode.setSpacingBefore(2f);
            stackCell.addElement(pCode);

            Paragraph pName = new Paragraph(truncate(asset.getName(), 32), nameFont);
            pName.setAlignment(Element.ALIGN_CENTER);
            pName.setLeading(nameFont.getSize() + 1.5f);
            stackCell.addElement(pName);

            card.addCell(stackCell);
        }

        outer.addElement(card);
        return outer;
    }

    private PdfPCell buildEmptyCell(float cellHeight) {
        PdfPCell empty = new PdfPCell(new Phrase(""));
        empty.setFixedHeight(cellHeight);
        empty.setBorder(Rectangle.NO_BORDER);
        return empty;
    }

    private BufferedImage renderQrBufferedImage(String content, int size) {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 1);

        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(content, BarcodeFormat.QR_CODE, size, size, hints);
            return MatrixToImageWriter.toBufferedImage(matrix);
        } catch (WriterException ex) {
            log.error("ZXing failed to encode QR payload", ex);
            throw new BusinessException("Không thể tạo mã QR cho thiết bị.");
        }
    }

    private byte[] encodePng(BufferedImage image) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "PNG", out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new BusinessException("Không thể xuất ảnh PNG mã QR.", ex);
        }
    }

    private float resolveCodeFontSize(int cols, int rows) {
        if (cols >= 4 || rows >= 10) {
            return 7.5f;
        }
        if (cols <= 2 && rows <= 5) {
            return 11f;
        }
        return 9f;
    }

    private float resolveBodyFontSize(int cols, int rows) {
        if (cols >= 4 || rows >= 10) {
            return 6.5f;
        }
        if (cols <= 2 && rows <= 5) {
            return 9f;
        }
        return 7.5f;
    }

    private float resolveSchoolFontSize(int cols, int rows) {
        if (cols >= 4 || rows >= 10) {
            return 5.5f;
        }
        if (cols <= 2 && rows <= 5) {
            return 7.5f;
        }
        return 6.5f;
    }

    private String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        String trimmed = text.trim();
        if (trimmed.length() <= maxLen) {
            return trimmed;
        }
        return trimmed.substring(0, maxLen - 1) + "…";
    }
}
