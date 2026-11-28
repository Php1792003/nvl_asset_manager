// backend/src/main/java/com/school/asset/service/InventoryService.java
package com.school.asset.service;

import com.school.asset.dto.InventoryScanResponse;
import com.school.asset.entity.Asset;
import com.school.asset.entity.InventoryItem;
import com.school.asset.entity.InventorySession;
import com.school.asset.entity.Location;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.InventoryResult;
import com.school.asset.entity.enums.InventoryStatus;
import com.school.asset.exception.BusinessException;
import com.school.asset.exception.ResourceNotFoundException;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.InventoryItemRepository;
import com.school.asset.repository.InventorySessionRepository;
import com.school.asset.repository.LocationRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.SecurityUtils;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Location-based QR inventory checking: snapshots expected assets, records scans (present / wrong location / extra),
 * closes the session to calculate missing items, and exports an Excel inventory report.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
public class InventoryService {

    private final InventorySessionRepository sessionRepository;
    private final InventoryItemRepository itemRepository;
    private final LocationRepository locationRepository;
    private final AssetRepository assetRepository;
    private final UserRepository userRepository;
    private final CodeGeneratorService codeGeneratorService;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public Page<InventorySession> findSessions(int page) {
        return sessionRepository.findAllByOrderByStartedAtDesc(
                PageRequest.of(Math.max(0, page), AppConstants.DEFAULT_PAGE_SIZE));
    }

    @Transactional(readOnly = true)
    public InventorySession getSession(Long id) {
        return sessionRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiên kiểm kê #" + id));
    }

    @Transactional(readOnly = true)
    public List<InventoryItem> getSessionItems(Long sessionId, InventoryResult filterResult) {
        return filterResult != null
                ? itemRepository.findBySessionIdAndResultOrdered(sessionId, filterResult)
                : itemRepository.findBySessionIdOrdered(sessionId);
    }

    @Transactional(readOnly = true)
    public List<Location> findAllLocations() {
        return locationRepository.findAllByOrderByNameAsc();
    }

    @Transactional
    public InventorySession startSession(Long locationId, String name, String note) {
        Location location = locationRepository.findById(locationId)
                .orElseThrow(() -> new ResourceNotFoundException("Vị trí kiểm kê không tồn tại."));

        if (sessionRepository.existsByLocationIdAndStatus(locationId, InventoryStatus.IN_PROGRESS)) {
            throw new BusinessException("Vị trí \"" + location.getName()
                    + "\" đang có một phiên kiểm kê chưa hoàn tất.");
        }

        User starter = userRepository.findById(SecurityUtils.requireCurrentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người tạo phiên."));

        LocalDateTime now = AppConstants.now();
        String code = codeGeneratorService.nextInventoryCode();
        String sessionName = StringUtils.hasText(name)
                ? name.trim()
                : "Kiểm kê " + location.getName() + " (" + now.format(AppConstants.DATE_FORMATTER) + ")";

        InventorySession session = new InventorySession();
        session.setCode(code);
        session.setName(sessionName);
        session.setLocation(location);
        session.setStatus(InventoryStatus.IN_PROGRESS);
        session.setStartedBy(starter);
        session.setStartedAt(now);
        session.setNote(StringUtils.hasText(note) ? note.trim() : null);

        InventorySession savedSession = sessionRepository.save(session);

        // Snapshot all active non-RETIRED assets currently assigned to this location
        List<Asset> expectedAssets = assetRepository
                .findByLocationIdAndDeletedFalseAndStatusNotOrderByAssetCodeAsc(locationId, AssetStatus.RETIRED);

        for (Asset asset : expectedAssets) {
            InventoryItem item = new InventoryItem();
            item.setSession(savedSession);
            item.setAsset(asset);
            item.setRegisteredLocation(asset.getLocation());
            item.setExpected(true);
            item.setScanned(false);
            item.setResult(InventoryResult.PENDING);
            itemRepository.save(item);
        }

        savedSession.setExpectedCount(expectedAssets.size());
        sessionRepository.save(savedSession);

        auditLogService.log("START_INVENTORY", "INVENTORY", savedSession.getId(),
                "Tạo phiên kiểm kê " + savedSession.getCode() + " tại " + location.getName()
                        + " (" + expectedAssets.size() + " thiết bị dự kiến)");
        return savedSession;
    }

    /**
     * Records a QR token or asset code scan in an active inventory session.
     */
    @Transactional
    public InventoryScanResponse scanAsset(Long sessionId, String rawCode) {
        InventorySession session = getSession(sessionId);
        if (!session.isInProgress()) {
            throw new BusinessException("Phiên kiểm kê này đã kết thúc, không thể quét thêm.");
        }
        if (!StringUtils.hasText(rawCode)) {
            throw new BusinessException("Vui lòng quét mã QR hoặc nhập mã thiết bị.");
        }

        String candidate = extractTokenOrCode(rawCode);
        Optional<Asset> assetOpt = assetRepository.findByQrToken(candidate);
        if (assetOpt.isEmpty()) {
            assetOpt = assetRepository.findByAssetCodeIgnoreCase(candidate);
        }
        if (assetOpt.isEmpty()) {
            int pending = (int) itemRepository.countBySessionIdAndResult(sessionId, InventoryResult.PENDING);
            return new InventoryScanResponse(false, false,
                    "Không tìm thấy thiết bị ứng với mã \"" + candidate + "\".",
                    null, null, null, null, null, null,
                    session.getExpectedCount(), session.getPresentCount(), pending,
                    session.getWrongLocationCount(), session.getExtraCount());
        }

        Asset asset = assetOpt.get();
        User scanner = userRepository.findById(SecurityUtils.requireCurrentUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người quét."));
        LocalDateTime now = AppConstants.now();

        Optional<InventoryItem> existingOpt = itemRepository.findBySessionIdAndAssetId(sessionId, asset.getId());
        InventoryItem item;
        boolean duplicate = false;
        String message;

        if (existingOpt.isPresent()) {
            item = existingOpt.get();
            if (item.isScanned()) {
                duplicate = true;
                message = "Thiết bị " + asset.getAssetCode() + " đã được quét trước đó (" + item.getResult().getLabel() + ").";
            } else {
                item.setScanned(true);
                item.setScannedAt(now);
                item.setScannedBy(scanner);
                item.setResult(InventoryResult.PRESENT);
                itemRepository.save(item);
                message = "Đủ: " + asset.getAssetCode() + " - " + asset.getName();
            }
        } else {
            // Asset was NOT expected at this location
            boolean wrongLocation = !asset.isDeleted()
                    && asset.getStatus() != AssetStatus.RETIRED
                    && asset.getLocation() != null
                    && !asset.getLocation().getId().equals(session.getLocation().getId());

            item = new InventoryItem();
            item.setSession(session);
            item.setAsset(asset);
            item.setRegisteredLocation(asset.getLocation());
            item.setExpected(false);
            item.setScanned(true);
            item.setScannedAt(now);
            item.setScannedBy(scanner);
            item.setResult(wrongLocation ? InventoryResult.WRONG_LOCATION : InventoryResult.EXTRA);
            item.setNote(wrongLocation
                    ? "Đăng ký tại: " + asset.getLocation().getName()
                    : (asset.isDeleted() || asset.getStatus() == AssetStatus.RETIRED
                    ? "Thiết bị đã xóa/thanh lý"
                    : "Thiết bị chưa gán vị trí"));
            itemRepository.save(item);

            message = wrongLocation
                    ? "Sai vị trí: " + asset.getAssetCode() + " (đăng ký tại " + asset.getLocation().getName() + ")"
                    : "Thừa: " + asset.getAssetCode() + " - " + asset.getName();
        }

        refreshCounts(session);
        sessionRepository.save(session);
        int pending = (int) itemRepository.countBySessionIdAndResult(sessionId, InventoryResult.PENDING);

        return new InventoryScanResponse(
                true,
                duplicate,
                message,
                asset.getAssetCode(),
                asset.getName(),
                item.getResult().name(),
                item.getResult().getLabel(),
                item.getResult().getBadgeClass(),
                item.getRegisteredLocation() != null ? item.getRegisteredLocation().getName() : "Chưa gán",
                session.getExpectedCount(),
                session.getPresentCount(),
                pending,
                session.getWrongLocationCount(),
                session.getExtraCount()
        );
    }

    @Transactional
    public InventorySession completeSession(Long sessionId, String closingNote) {
        InventorySession session = getSession(sessionId);
        if (!session.isInProgress()) {
            throw new BusinessException("Phiên kiểm kê này đã kết thúc trước đó.");
        }

        List<InventoryItem> pendingItems = itemRepository.findBySessionIdAndResultOrdered(
                sessionId, InventoryResult.PENDING);
        for (InventoryItem item : pendingItems) {
            item.setResult(InventoryResult.MISSING);
            if (!StringUtils.hasText(item.getNote())) {
                item.setNote(item.getAsset().getStatus() == AssetStatus.ON_LOAN
                        ? "Không quét thấy (đang ghi nhận ở trạng thái Đang mượn)"
                        : "Không tìm thấy tại vị trí khi kiểm kê");
            }
            itemRepository.save(item);
        }

        session.setStatus(InventoryStatus.COMPLETED);
        session.setCompletedAt(AppConstants.now());
        if (StringUtils.hasText(closingNote)) {
            session.setNote(closingNote.trim());
        }
        refreshCounts(session);
        InventorySession saved = sessionRepository.save(session);

        auditLogService.log("COMPLETE_INVENTORY", "INVENTORY", saved.getId(),
                "Hoàn tất kiểm kê " + saved.getCode() + " tại " + saved.getLocation().getName()
                        + " (Đủ: " + saved.getPresentCount()
                        + ", Thiếu: " + saved.getMissingCount()
                        + ", Sai vị trí: " + saved.getWrongLocationCount()
                        + ", Thừa: " + saved.getExtraCount() + ")");
        return saved;
    }

    @Transactional
    public void cancelSession(Long sessionId) {
        InventorySession session = getSession(sessionId);
        if (!session.isInProgress()) {
            throw new BusinessException("Chỉ có thể hủy phiên kiểm kê đang diễn ra.");
        }
        session.setStatus(InventoryStatus.CANCELLED);
        session.setCompletedAt(AppConstants.now());
        sessionRepository.save(session);
        auditLogService.log("CANCEL_INVENTORY", "INVENTORY", session.getId(),
                "Hủy phiên kiểm kê " + session.getCode());
    }

    @Transactional(readOnly = true)
    public byte[] exportSessionExcel(Long sessionId) {
        InventorySession session = getSession(sessionId);
        List<InventoryItem> items = itemRepository.findBySessionIdOrdered(sessionId);

        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // Sheet 1: Summary
            Sheet summary = workbook.createSheet("TongHopKiemKe");
            String[][] rows = {
                    {"Mã phiên kiểm kê", session.getCode()},
                    {"Tên phiên", session.getName()},
                    {"Vị trí kiểm kê", session.getLocation().getDisplayName()},
                    {"Trạng thái", session.getStatus().getLabel()},
                    {"Người thực hiện", session.getStartedBy().getFullName()},
                    {"Bắt đầu", session.getStartedAt().format(AppConstants.DATETIME_FORMATTER)},
                    {"Hoàn tất", session.getCompletedAt() != null ? session.getCompletedAt().format(AppConstants.DATETIME_FORMATTER) : "-"},
                    {"Tổng dự kiến", String.valueOf(session.getExpectedCount())},
                    {"Đủ (có mặt)", String.valueOf(session.getPresentCount())},
                    {"Thiếu", String.valueOf(session.getMissingCount())},
                    {"Sai vị trí", String.valueOf(session.getWrongLocationCount())},
                    {"Thừa", String.valueOf(session.getExtraCount())},
                    {"Ghi chú", session.getNote() != null ? session.getNote() : ""}
            };
            for (int i = 0; i < rows.length; i++) {
                Row r = summary.createRow(i);
                r.createCell(0).setCellValue(rows[i][0]);
                r.createCell(1).setCellValue(rows[i][1]);
            }
            summary.autoSizeColumn(0);
            summary.autoSizeColumn(1);

            // Sheet 2: Detailed items
            Sheet detail = workbook.createSheet("ChiTietThietBi");
            String[] headers = {
                    "STT", "Mã thiết bị", "Tên thiết bị", "Loại thiết bị",
                    "Trạng thái hệ thống", "Vị trí đăng ký", "Dự kiến có mặt",
                    "Đã quét", "Thời gian quét", "Kết quả kiểm kê", "Ghi chú"
            };
            Row hRow = detail.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = hRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            for (int i = 0; i < items.size(); i++) {
                InventoryItem it = items.get(i);
                Row r = detail.createRow(i + 1);
                r.createCell(0).setCellValue(i + 1);
                r.createCell(1).setCellValue(it.getAsset().getAssetCode());
                r.createCell(2).setCellValue(it.getAsset().getName());
                r.createCell(3).setCellValue(it.getAsset().getCategory().getName());
                r.createCell(4).setCellValue(it.getAsset().getStatus().getLabel());
                r.createCell(5).setCellValue(it.getRegisteredLocation() != null ? it.getRegisteredLocation().getName() : "Chưa gán");
                r.createCell(6).setCellValue(it.isExpected() ? "Có" : "Không");
                r.createCell(7).setCellValue(it.isScanned() ? "Đã quét" : "Chưa quét");
                r.createCell(8).setCellValue(it.getScannedAt() != null ? it.getScannedAt().format(AppConstants.DATETIME_FORMATTER) : "-");
                r.createCell(9).setCellValue(it.getResult().getLabel());
                r.createCell(10).setCellValue(it.getNote() != null ? it.getNote() : "");
            }

            for (int i = 0; i < headers.length; i++) {
                detail.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            log.error("Failed to export inventory Excel for session {}", sessionId, ex);
            throw new BusinessException("Không thể xuất báo cáo kiểm kê Excel.");
        }
    }

    private void refreshCounts(InventorySession session) {
        Long id = session.getId();
        session.setExpectedCount((int) itemRepository.countBySessionIdAndExpectedTrue(id));
        session.setPresentCount((int) itemRepository.countBySessionIdAndResult(id, InventoryResult.PRESENT));
        session.setMissingCount((int) itemRepository.countBySessionIdAndResult(id, InventoryResult.MISSING));
        session.setWrongLocationCount((int) itemRepository.countBySessionIdAndResult(id, InventoryResult.WRONG_LOCATION));
        session.setExtraCount((int) itemRepository.countBySessionIdAndResult(id, InventoryResult.EXTRA));
    }

    private String extractTokenOrCode(String rawInput) {
        String trimmed = rawInput.trim();
        int idx = trimmed.indexOf("/scan/");
        if (idx >= 0) {
            String after = trimmed.substring(idx + "/scan/".length());
            int q = after.indexOf('?');
            if (q >= 0) {
                after = after.substring(0, q);
            }
            int slash = after.indexOf('/');
            if (slash >= 0) {
                after = after.substring(0, slash);
            }
            return after.trim();
        }
        return trimmed;
    }
}
