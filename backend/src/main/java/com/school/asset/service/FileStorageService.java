// backend/src/main/java/com/school/asset/service/FileStorageService.java
package com.school.asset.service;

import com.school.asset.config.AppProperties;
import com.school.asset.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Handles validated image uploads (<= 5MB, jpg/png/webp with magic-byte check)
 * saved under the configured {@code app.upload.dir} with UUID file names.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageService {

    private static final Set<String> SAFE_SUBDIRS = Set.of("assets", "returns", "damages");

    private final AppProperties appProperties;

    /**
     * Validates and stores an uploaded image, returning its public URL path (e.g. {@code /uploads/assets/{uuid}.jpg}).
     * Returns {@code null} when no file is provided.
     */
    public String storeImage(MultipartFile file, String subDir) {
        if (file == null || file.isEmpty()) {
            return null;
        }
        String normalizedSubDir = SAFE_SUBDIRS.contains(subDir) ? subDir : "assets";

        long maxBytes = appProperties.getUpload().getMaxSizeBytes();
        if (file.getSize() > maxBytes) {
            throw new BusinessException("Ảnh tải lên vượt quá dung lượng tối đa 5MB.");
        }

        String extension = extractExtension(file.getOriginalFilename());
        boolean extAllowed = appProperties.getUpload().getAllowedExtensions().stream()
                .anyMatch(e -> e.equalsIgnoreCase(extension));
        if (!extAllowed) {
            throw new BusinessException("Chỉ chấp nhận tệp ảnh định dạng JPG, PNG hoặc WEBP.");
        }

        String contentType = file.getContentType();
        if (StringUtils.hasText(contentType)) {
            boolean mimeAllowed = appProperties.getUpload().getAllowedContentTypes().stream()
                    .anyMatch(m -> m.equalsIgnoreCase(contentType));
            if (!mimeAllowed) {
                throw new BusinessException("Loại tệp không hợp lệ. Vui lòng chọn ảnh JPG, PNG hoặc WEBP.");
            }
        }

        validateImageMagicBytes(file);

        String targetExtension = "jpeg".equalsIgnoreCase(extension) ? "jpg" : extension.toLowerCase(Locale.ROOT);
        String filename = UUID.randomUUID() + "." + targetExtension;

        Path rootDir = Paths.get(appProperties.getUpload().getDir()).toAbsolutePath().normalize();
        Path targetDir = rootDir.resolve(normalizedSubDir).normalize();
        if (!targetDir.startsWith(rootDir)) {
            throw new BusinessException("Đường dẫn lưu tệp không hợp lệ.");
        }

        try {
            Files.createDirectories(targetDir);
            Path destination = targetDir.resolve(filename).normalize();
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, destination, StandardCopyOption.REPLACE_EXISTING);
            }
            return "/uploads/" + normalizedSubDir + "/" + filename;
        } catch (IOException ex) {
            log.error("Failed to save uploaded image into {}", targetDir, ex);
            throw new BusinessException("Không thể lưu tệp ảnh lên máy chủ. Vui lòng thử lại.");
        }
    }

    /**
     * Resolves a stored public upload URL ({@code /uploads/...}) to a verified local path if it exists.
     */
    public Optional<Path> resolveExistingPath(String publicUrl) {
        if (!StringUtils.hasText(publicUrl) || !publicUrl.startsWith("/uploads/")) {
            return Optional.empty();
        }
        String relativePath = publicUrl.substring("/uploads/".length());
        Path rootDir = Paths.get(appProperties.getUpload().getDir()).toAbsolutePath().normalize();
        Path filePath = rootDir.resolve(relativePath).normalize();
        if (!filePath.startsWith(rootDir) || !Files.isRegularFile(filePath)) {
            return Optional.empty();
        }
        return Optional.of(filePath);
    }

    /**
     * Deletes a previously uploaded file referenced by its public URL (/uploads/...), ignoring missing files.
     */
    public void deleteQuietly(String publicUrl) {
        if (!StringUtils.hasText(publicUrl) || !publicUrl.startsWith("/uploads/")) {
            return;
        }
        String relativePath = publicUrl.substring("/uploads/".length());
        Path rootDir = Paths.get(appProperties.getUpload().getDir()).toAbsolutePath().normalize();
        Path filePath = rootDir.resolve(relativePath).normalize();
        if (!filePath.startsWith(rootDir)) {
            return;
        }
        try {
            Files.deleteIfExists(filePath);
        } catch (IOException ex) {
            log.warn("Could not delete old file {}: {}", filePath, ex.getMessage());
        }
    }

    private String extractExtension(String originalFilename) {
        if (!StringUtils.hasText(originalFilename)) {
            return "";
        }
        int dot = originalFilename.lastIndexOf('.');
        if (dot < 0 || dot == originalFilename.length() - 1) {
            return "";
        }
        return originalFilename.substring(dot + 1).trim().toLowerCase(Locale.ROOT);
    }

    private void validateImageMagicBytes(MultipartFile file) {
        byte[] header = new byte[12];
        int read;
        try (InputStream in = file.getInputStream()) {
            read = in.read(header);
        } catch (IOException ex) {
            throw new BusinessException("Không thể đọc nội dung tệp ảnh tải lên.");
        }

        if (read < 4) {
            throw new BusinessException("Tệp ảnh bị lỗi hoặc không hợp lệ.");
        }

        boolean isJpeg = (header[0] & 0xFF) == 0xFF
                && (header[1] & 0xFF) == 0xD8
                && (header[2] & 0xFF) == 0xFF;

        boolean isPng = (header[0] & 0xFF) == 0x89
                && header[1] == 0x50
                && header[2] == 0x4E
                && header[3] == 0x47;

        boolean isWebp = read >= 12
                && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';

        if (!isJpeg && !isPng && !isWebp) {
            throw new BusinessException("Nội dung tệp không phải ảnh JPG, PNG hoặc WEBP hợp lệ.");
        }
    }
}
