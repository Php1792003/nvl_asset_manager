// backend/src/main/java/com/school/asset/service/LocationService.java
package com.school.asset.service;

import com.school.asset.dto.LocationForm;
import com.school.asset.entity.Location;
import com.school.asset.exception.BusinessException;
import com.school.asset.exception.ResourceNotFoundException;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.InventoryItemRepository;
import com.school.asset.repository.InventorySessionRepository;
import com.school.asset.repository.LocationRepository;
import com.school.asset.util.SchoolCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Manages school classrooms, functional rooms, warehouses, and equipment locations.
 */
@Service
@RequiredArgsConstructor
public class LocationService {

    private static final List<String> DEFAULT_BUILDING_SUGGESTIONS = List.of(
            "Khu Phòng học",
            "Khu Bộ môn",
            "Khu Hiệu bộ",
            "Khu Hành chính",
            "Khu Thư viện",
            "Khu Thể chất",
            "Khu Phục vụ",
            "Cổng trường"
    );

    private final LocationRepository locationRepository;
    private final AssetRepository assetRepository;
    private final InventorySessionRepository inventorySessionRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public List<Location> findLocations(String keyword, String building) {
        List<Location> all = locationRepository.findAllByOrderByBuildingAscFloorAscNameAsc();
        String kw = StringUtils.hasText(keyword) ? keyword.trim().toLowerCase(Locale.ROOT) : null;
        String bld = StringUtils.hasText(building) ? building.trim() : null;

        if (kw == null && bld == null) {
            return all;
        }

        return all.stream()
                .filter(loc -> {
                    if (bld != null) {
                        if (loc.getBuilding() == null || !loc.getBuilding().trim().equalsIgnoreCase(bld)) {
                            return false;
                        }
                    }
                    if (kw != null) {
                        boolean matchName = loc.getName() != null && loc.getName().toLowerCase(Locale.ROOT).contains(kw);
                        boolean matchBld = loc.getBuilding() != null && loc.getBuilding().toLowerCase(Locale.ROOT).contains(kw);
                        boolean matchDesc = loc.getDescription() != null && loc.getDescription().toLowerCase(Locale.ROOT).contains(kw);
                        return matchName || matchBld || matchDesc;
                    }
                    return true;
                })
                .toList();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public List<Location> findAllLocations() {
        return locationRepository.findAllByOrderByBuildingAscFloorAscNameAsc();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Location getById(Long id) {
        return locationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phòng học / vị trí #" + id));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Map<Long, Long> countActiveAssetsPerLocation() {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : assetRepository.countActiveAssetsByLocationId()) {
            if (row[0] instanceof Long locId && row[1] instanceof Number cnt) {
                counts.put(locId, cnt.longValue());
            }
        }
        return counts;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public List<String> findExistingBuildings() {
        return locationRepository.findDistinctBuildings();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public List<String> findBuildingSuggestions() {
        Set<String> merged = new LinkedHashSet<>();
        merged.addAll(locationRepository.findDistinctBuildings());
        merged.addAll(DEFAULT_BUILDING_SUGGESTIONS);
        merged.addAll(SchoolCatalog.CAMPUSES);
        return new ArrayList<>(merged);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Location createLocation(LocationForm form) {
        String normalizedName = trimToNull(form.getName());
        if (normalizedName == null) {
            throw new BusinessException("Tên phòng học / vị trí không được để trống.");
        }
        if (locationRepository.existsByNameIgnoreCase(normalizedName)) {
            throw new BusinessException("Phòng học / vị trí \"" + normalizedName + "\" đã tồn tại trong hệ thống.");
        }

        Location location = new Location();
        location.setName(normalizedName);
        location.setBuilding(trimToNull(form.getBuilding()));
        location.setFloor(form.getFloor());
        location.setDescription(trimToNull(form.getDescription()));

        Location saved = locationRepository.save(location);
        auditLogService.log("LOCATION_CREATE", "Location", saved.getId(),
                "Thêm phòng học / vị trí mới: " + saved.getDisplayName());
        return saved;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Location updateLocation(Long id, LocationForm form) {
        Location location = getById(id);
        String normalizedName = trimToNull(form.getName());
        if (normalizedName == null) {
            throw new BusinessException("Tên phòng học / vị trí không được để trống.");
        }
        if (locationRepository.existsByNameIgnoreCaseAndIdNot(normalizedName, id)) {
            throw new BusinessException("Tên phòng học / vị trí \"" + normalizedName + "\" đã được sử dụng bởi vị trí khác.");
        }

        String oldDisplay = location.getDisplayName();
        location.setName(normalizedName);
        location.setBuilding(trimToNull(form.getBuilding()));
        location.setFloor(form.getFloor());
        location.setDescription(trimToNull(form.getDescription()));

        Location saved = locationRepository.save(location);
        auditLogService.log("LOCATION_UPDATE", "Location", saved.getId(),
                "Cập nhật phòng học / vị trí: " + oldDisplay + " -> " + saved.getDisplayName());
        return saved;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public void deleteLocation(Long id) {
        Location location = getById(id);

        long activeAssets = assetRepository.countByLocationIdAndDeletedFalse(id);
        if (activeAssets > 0) {
            throw new BusinessException("Không thể xóa \"" + location.getName() + "\" vì hiện còn "
                    + activeAssets + " thiết bị đang đặt tại vị trí này. Vui lòng chuyển thiết bị sang vị trí khác trước.");
        }
        if (assetRepository.existsByLocationId(id)) {
            throw new BusinessException("Không thể xóa \"" + location.getName()
                    + "\" vì vẫn còn dữ liệu lịch sử thiết bị gắn với vị trí này.");
        }
        if (inventorySessionRepository.existsByLocationId(id)
                || inventoryItemRepository.existsByRegisteredLocationId(id)) {
            throw new BusinessException("Không thể xóa \"" + location.getName()
                    + "\" vì vị trí này đã có dữ liệu phiên kiểm kê trong hệ thống.");
        }

        String displayName = location.getDisplayName();
        locationRepository.delete(location);
        auditLogService.log("LOCATION_DELETE", "Location", id,
                "Xóa phòng học / vị trí: " + displayName);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
