// backend/src/main/java/com/school/asset/util/PdfFontHelper.java
package com.school.asset.util;

import com.lowagie.text.Font;
import com.lowagie.text.pdf.BaseFont;
import lombok.extern.slf4j.Slf4j;

import java.awt.Color;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Resolves a Unicode TrueType font (DejaVu Sans / Arial / Segoe UI / Liberation Sans)
 * so OpenPDF renders Vietnamese diacritics accurately across Windows and Linux Docker hosts.
 */
@Slf4j
public final class PdfFontHelper {

    private static final List<String> REGULAR_CANDIDATES = List.of(
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
            "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf",
            "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
            "C:/Windows/Fonts/arial.ttf",
            "C:/Windows/Fonts/segoeui.ttf",
            "C:/Windows/Fonts/tahoma.ttf",
            "/System/Library/Fonts/Supplemental/Arial.ttf"
    );

    private static final List<String> BOLD_CANDIDATES = List.of(
            "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
            "/usr/share/fonts/truetype/noto/NotoSans-Bold.ttf",
            "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
            "C:/Windows/Fonts/arialbd.ttf",
            "C:/Windows/Fonts/segoeuib.ttf",
            "C:/Windows/Fonts/tahomabd.ttf",
            "/System/Library/Fonts/Supplemental/Arial Bold.ttf"
    );

    private PdfFontHelper() {
    }

    public static BaseFont loadRegularBaseFont() {
        BaseFont bf = tryClasspathFont("/fonts/DejaVuSans.ttf");
        if (bf != null) {
            return bf;
        }
        bf = tryFileSystemFonts(REGULAR_CANDIDATES);
        if (bf != null) {
            return bf;
        }
        return fallbackHelvetica();
    }

    public static BaseFont loadBoldBaseFont() {
        BaseFont bf = tryClasspathFont("/fonts/DejaVuSans-Bold.ttf");
        if (bf != null) {
            return bf;
        }
        bf = tryFileSystemFonts(BOLD_CANDIDATES);
        if (bf != null) {
            return bf;
        }
        return loadRegularBaseFont();
    }

    public static Font regular(float size, Color color) {
        return new Font(loadRegularBaseFont(), size, Font.NORMAL, color);
    }

    public static Font bold(float size, Color color) {
        return new Font(loadBoldBaseFont(), size, Font.BOLD, color);
    }

    public static Font italic(float size, Color color) {
        return new Font(loadRegularBaseFont(), size, Font.ITALIC, color);
    }

    private static BaseFont tryClasspathFont(String resourcePath) {
        try (InputStream in = PdfFontHelper.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                return null;
            }
            byte[] bytes = in.readAllBytes();
            return BaseFont.createFont(resourcePath, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, bytes, null);
        } catch (Exception ex) {
            log.debug("Classpath font {} unavailable: {}", resourcePath, ex.getMessage());
            return null;
        }
    }

    private static BaseFont tryFileSystemFonts(List<String> candidates) {
        for (String pathStr : candidates) {
            try {
                Path path = Path.of(pathStr);
                if (Files.isRegularFile(path)) {
                    return BaseFont.createFont(pathStr, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
                }
            } catch (Exception ex) {
                log.debug("System font {} could not be loaded: {}", pathStr, ex.getMessage());
            }
        }
        return null;
    }

    private static BaseFont fallbackHelvetica() {
        log.warn("No Unicode TrueType font found on host; falling back to Helvetica (Vietnamese glyphs may be limited).");
        try {
            return BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot initialize PDF fallback font", ex);
        }
    }
}
