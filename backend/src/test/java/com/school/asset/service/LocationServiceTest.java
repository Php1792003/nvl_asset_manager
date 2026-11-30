// backend/src/test/java/com/school/asset/service/LocationServiceTest.java
package com.school.asset.service;

import com.school.asset.dto.LocationForm;
import com.school.asset.entity.Location;
import com.school.asset.exception.BusinessException;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.InventoryItemRepository;
import com.school.asset.repository.InventorySessionRepository;
import com.school.asset.repository.LocationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LocationServiceTest {

    @Mock
    private LocationRepository locationRepository;
    @Mock
    private AssetRepository assetRepository;
    @Mock
    private InventorySessionRepository inventorySessionRepository;
    @Mock
    private InventoryItemRepository inventoryItemRepository;
    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private LocationService locationService;

    @Test
    void createLocation_savesNormalizedRoomAndLogsAudit() {
        LocationForm form = new LocationForm();
        form.setName("  Phòng học 9/5  ");
        form.setBuilding("  Phân hiệu 1  ");
        form.setFloor(2);
        form.setDescription("  Phòng mở rộng năm học 2026-2027  ");

        when(locationRepository.existsByNameIgnoreCase("Phòng học 9/5")).thenReturn(false);
        when(locationRepository.save(any(Location.class))).thenAnswer(inv -> {
            Location loc = inv.getArgument(0);
            loc.setId(42L);
            return loc;
        });

        Location created = locationService.createLocation(form);

        assertEquals(42L, created.getId());
        assertEquals("Phòng học 9/5", created.getName());
        assertEquals("Phân hiệu 1", created.getBuilding());
        assertEquals(2, created.getFloor());
        assertEquals("Phòng mở rộng năm học 2026-2027", created.getDescription());
        verify(auditLogService).log(eq("LOCATION_CREATE"), eq("Location"), eq(42L), any());
    }

    @Test
    void createLocation_rejectsDuplicateName() {
        LocationForm form = new LocationForm();
        form.setName("Phòng Tin học 1");

        when(locationRepository.existsByNameIgnoreCase("Phòng Tin học 1")).thenReturn(true);

        assertThrows(BusinessException.class, () -> locationService.createLocation(form));
        verify(locationRepository, never()).save(any());
    }

    @Test
    void updateLocation_updatesFieldsAndClearsBlankOptionalFields() {
        Location existing = new Location();
        existing.setId(10L);
        existing.setName("Phòng 8/1");
        existing.setBuilding("Khu Phòng học");
        existing.setFloor(1);

        LocationForm form = new LocationForm();
        form.setName("Phòng STEM mới");
        form.setBuilding("   ");
        form.setFloor(3);
        form.setDescription("Phòng thực hành liên môn");

        when(locationRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(locationRepository.existsByNameIgnoreCaseAndIdNot("Phòng STEM mới", 10L)).thenReturn(false);
        when(locationRepository.save(any(Location.class))).thenAnswer(inv -> inv.getArgument(0));

        Location updated = locationService.updateLocation(10L, form);

        assertEquals("Phòng STEM mới", updated.getName());
        assertNull(updated.getBuilding());
        assertEquals(3, updated.getFloor());
        verify(auditLogService).log(eq("LOCATION_UPDATE"), eq("Location"), eq(10L), any());
    }

    @Test
    void deleteLocation_blocksWhenActiveAssetsExist() {
        Location existing = new Location();
        existing.setId(5L);
        existing.setName("Phòng Bộ Môn Tin");

        when(locationRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(assetRepository.countByLocationIdAndDeletedFalse(5L)).thenReturn(12L);

        assertThrows(BusinessException.class, () -> locationService.deleteLocation(5L));
        verify(locationRepository, never()).delete(any());
    }

    @Test
    void deleteLocation_blocksWhenInventoryHistoryExists() {
        Location existing = new Location();
        existing.setId(6L);
        existing.setName("Phòng trống cũ");

        when(locationRepository.findById(6L)).thenReturn(Optional.of(existing));
        when(assetRepository.countByLocationIdAndDeletedFalse(6L)).thenReturn(0L);
        when(assetRepository.existsByLocationId(6L)).thenReturn(false);
        when(inventorySessionRepository.existsByLocationId(6L)).thenReturn(true);

        assertThrows(BusinessException.class, () -> locationService.deleteLocation(6L));
        verify(locationRepository, never()).delete(any());
    }

    @Test
    void deleteLocation_deletesUnusedLocationAndLogsAudit() {
        Location existing = new Location();
        existing.setId(99L);
        existing.setName("Phòng tạm");

        when(locationRepository.findById(99L)).thenReturn(Optional.of(existing));
        when(assetRepository.countByLocationIdAndDeletedFalse(99L)).thenReturn(0L);
        when(assetRepository.existsByLocationId(99L)).thenReturn(false);
        when(inventorySessionRepository.existsByLocationId(99L)).thenReturn(false);
        when(inventoryItemRepository.existsByRegisteredLocationId(99L)).thenReturn(false);

        locationService.deleteLocation(99L);

        verify(locationRepository).delete(existing);
        verify(auditLogService).log(eq("LOCATION_DELETE"), eq("Location"), eq(99L), any());
    }
}
