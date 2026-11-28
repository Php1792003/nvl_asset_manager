// backend/src/main/java/com/school/asset/service/AssetService.java
package com.school.asset.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.asset.dto.AssetForm;
import com.school.asset.dto.HealthPointDto;
import com.school.asset.entity.Asset;
import com.school.asset.entity.Category;
import com.school.asset.entity.Location;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.HealthLevel;
import com.school.asset.exception.BusinessException;
import com.school.asset.exception.ResourceNotFoundException;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.AssetSpecifications;
import com.school.asset.repository.CategoryRepository;
import com.school.asset.repository.HealthHistoryRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.LocationRepository;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collections;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class AssetService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "assetCode", "name", "purchaseDate", "purchasePrice",
            "status", "conditionLevel", "healthScore", "createdAt"
    );

    private final AssetRepository assetRepository;
    private final CategoryRepository categoryRepository;
    private final LocationRepository locationRepository;
    private final LoanRepository loanRepository;
    private final HealthHistoryRepository healthHistoryRepository;
    private final CodeGeneratorService codeGeneratorService;
    private final FileStorageService fileStorageService;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Page<Asset> searchAssets(String keyword,
                                    Long categoryId,
                                    Long locationId,
                                    AssetStatus status,
                                    ConditionLevel conditionLevel,
                                    HealthLevel healthLevel,
                                    int page,
                                    String sortField,
                                    String sortDir) {
        String safeSort = ALLOWED_SORT_FIELDS.contains(sortField) ? sortField : "assetCode";
        Sort.Direction direction = "desc".equalsIgnoreCase(sortDir) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Pageable pageable = PageRequest.of(Math.max(0, page), AppConstants.DEFAULT_PAGE_SIZE,
                Sort.by(direction, safeSort));

        return assetRepository.findAll(
                AssetSpecifications.filter(keyword, categoryId, locationId, status, conditionLevel, healthLevel),
                pageable);
    }

    @Transactional(readOnly = true)
    public Asset getActiveById(Long id) {
        return assetRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thiết bị với ID " + id));
    }

    @Transactional(readOnly = true)
    public Asset getActiveByQrToken(String qrToken) {
        if (!StringUtils.hasText(qrToken)) {
            throw new ResourceNotFoundException("Mã QR không hợp lệ.");
        }
        return assetRepository.findByQrTokenAndDeletedFalse(qrToken.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thiết bị ứng với mã QR này (hoặc mã đã bị vô hiệu hóa)."));
    }

    @Transactional(readOnly = true)
    public Asset getActiveByCode(String assetCode) {
        if (!StringUtils.hasText(assetCode)) {
            throw new ResourceNotFoundException("Mã thiết bị không được để trống.");
        }
        return assetRepository.findByAssetCodeIgnoreCaseAndDeletedFalse(assetCode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thiết bị có mã \"" + assetCode.trim() + "\"."));
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Asset createAsset(AssetForm form, MultipartFile imageFile) {
        validateDates(form);
        Category category = resolveCategory(form.getCategoryId());
        Location location = resolveLocation(form.getLocationId());

        Asset asset = new Asset();
        asset.setAssetCode(codeGeneratorService.nextAssetCode());
        asset.setQrToken(codeGeneratorService.nextQrToken());
        applyEditableFields(asset, form, category, location);

        AssetStatus initialStatus = form.getStatus() != null ? form.getStatus() : AssetStatus.AVAILABLE;
        if (initialStatus == AssetStatus.ON_LOAN) {
            throw new BusinessException("Không thể đặt trạng thái 'Đang mượn' khi tạo mới. Vui lòng thực hiện qua chức năng Cấp phát.");
        }
        asset.setStatus(initialStatus);

        if (imageFile != null && !imageFile.isEmpty()) {
            asset.setImageUrl(fileStorageService.storeImage(imageFile, "assets"));
        }

        Asset saved = assetRepository.save(asset);
        auditLogService.log("CREATE_ASSET", "ASSET", saved.getId(),
                "Thêm thiết bị " + saved.getAssetCode() + " - " + saved.getName());
        return saved;
    }

    /**
     * Used by {@link AssetExcelService} to persist each validated row inside its own transaction.
     */
    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Asset createImportedAsset(AssetForm form) {
        Category category = resolveCategory(form.getCategoryId());
        Location location = resolveLocation(form.getLocationId());

        Asset asset = new Asset();
        asset.setAssetCode(codeGeneratorService.nextAssetCode());
        asset.setQrToken(codeGeneratorService.nextQrToken());
        applyEditableFields(asset, form, category, location);
        asset.setStatus(AssetStatus.AVAILABLE);
        return assetRepository.save(asset);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Asset updateAsset(Long id, AssetForm form, MultipartFile imageFile) {
        validateDates(form);
        Asset asset = getActiveById(id);
        Category category = resolveCategory(form.getCategoryId());
        Location location = resolveLocation(form.getLocationId());

        boolean hasOpenLoan = loanRepository.existsByAssetIdAndReturnedAtIsNull(id);
        AssetStatus targetStatus = form.getStatus() != null ? form.getStatus() : asset.getStatus();
        if (hasOpenLoan && targetStatus != AssetStatus.ON_LOAN) {
            throw new BusinessException("Thiết bị đang có phiếu mượn chưa trả. Vui lòng nhận trả trước khi đổi trạng thái.");
        }
        if (!hasOpenLoan && targetStatus == AssetStatus.ON_LOAN) {
            throw new BusinessException("Không thể chuyển thủ công sang trạng thái 'Đang mượn'. Hãy thực hiện qua chức năng Cấp phát.");
        }

        String oldImageUrl = asset.getImageUrl();
        applyEditableFields(asset, form, category, location);
        asset.setStatus(targetStatus);

        if (imageFile != null && !imageFile.isEmpty()) {
            String storedUrl = fileStorageService.storeImage(imageFile, "assets");
            asset.setImageUrl(storedUrl);
            fileStorageService.deleteQuietly(oldImageUrl);
        } else if (form.isRemoveImage()) {
            asset.setImageUrl(null);
            fileStorageService.deleteQuietly(oldImageUrl);
        }

        Asset saved = assetRepository.save(asset);
        auditLogService.log("UPDATE_ASSET", "ASSET", saved.getId(),
                "Cập nhật thiết bị " + saved.getAssetCode() + " - " + saved.getName()
                        + " (trạng thái: " + saved.getStatus().getLabel()
                        + ", tình trạng: " + saved.getConditionLevel().getLabel() + ")");
        return saved;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public void softDeleteAsset(Long id) {
        Asset asset = getActiveById(id);
        if (asset.getStatus() == AssetStatus.ON_LOAN || loanRepository.existsByAssetIdAndReturnedAtIsNull(id)) {
            throw new BusinessException("Không thể xóa thiết bị đang được mượn. Vui lòng thu hồi thiết bị trước.");
        }
        asset.markDeleted(AppConstants.now());
        assetRepository.save(asset);
        auditLogService.log("DELETE_ASSET", "ASSET", asset.getId(),
                "Xóa mềm thiết bị " + asset.getAssetCode() + " - " + asset.getName());
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Asset regenerateQrToken(Long id) {
        Asset asset = getActiveById(id);
        String oldToken = asset.getQrToken();
        String newToken = codeGeneratorService.nextQrToken();
        asset.setQrToken(newToken);
        Asset saved = assetRepository.save(asset);

        auditLogService.log("REGENERATE_QR", "ASSET", saved.getId(),
                "Sinh lại mã QR cho thiết bị " + saved.getAssetCode()
                        + " (mã cũ " + shortToken(oldToken) + " đã bị vô hiệu hóa, mã mới " + shortToken(newToken) + ")");
        return saved;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public Asset updateStatusQuick(Long id, AssetStatus newStatus, ConditionLevel newCondition, String note) {
        Asset asset = getActiveById(id);
        if (loanRepository.existsByAssetIdAndReturnedAtIsNull(id)) {
            throw new BusinessException("Thiết bị đang được mượn, không thể đổi trạng thái trực tiếp.");
        }
        if (newStatus == AssetStatus.ON_LOAN) {
            throw new BusinessException("Vui lòng dùng chức năng Cấp phát để chuyển sang Đang mượn.");
        }
        AssetStatus oldStatus = asset.getStatus();
        asset.setStatus(newStatus);
        if (newCondition != null) {
            asset.setConditionLevel(newCondition);
        }
        if (StringUtils.hasText(note)) {
            asset.setNote(note.trim());
        }
        Asset saved = assetRepository.save(asset);
        auditLogService.log("UPDATE_ASSET_STATUS", "ASSET", saved.getId(),
                "Đổi trạng thái " + saved.getAssetCode() + ": " + oldStatus.getLabel() + " -> " + newStatus.getLabel());
        return saved;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public List<Asset> findAssetsForQrPrint(List<Long> assetIds) {
        if (assetIds == null || assetIds.isEmpty()) {
            throw new BusinessException("Vui lòng chọn ít nhất một thiết bị để in tem QR.");
        }
        List<Asset> assets = assetRepository.findByIdInAndDeletedFalseOrderByAssetCodeAsc(assetIds);
        if (assets.isEmpty()) {
            throw new BusinessException("Không tìm thấy thiết bị hợp lệ nào trong danh sách đã chọn.");
        }
        return assets;
    }

    @Transactional(readOnly = true)
    public List<HealthPointDto> getHealthHistory(Long assetId) {
        getActiveById(assetId);
        return healthHistoryRepository.findByAssetIdOrderByComputedAtAsc(assetId).stream()
                .map(HealthPointDto::from)
                .toList();
    }

    public List<String> parseRiskFactors(String riskFactorsJson) {
        if (!StringUtils.hasText(riskFactorsJson)) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(riskFactorsJson, new TypeReference<>() {});
        } catch (Exception ex) {
            log.debug("Could not parse riskFactors JSON: {}", ex.getMessage());
            return List.of(riskFactorsJson);
        }
    }

    @Transactional(readOnly = true)
    public List<Category> findAllCategories() {
        return categoryRepository.findAllByOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public List<Location> findAllLocations() {
        return locationRepository.findAllByOrderByNameAsc();
    }

    private void applyEditableFields(Asset asset, AssetForm form, Category category, Location location) {
        asset.setName(form.getName().trim());
        asset.setCategory(category);
        asset.setLocation(location);
        asset.setBrand(trimToNull(form.getBrand()));
        asset.setModel(trimToNull(form.getModel()));
        asset.setSerialNumber(trimToNull(form.getSerialNumber()));
        asset.setPurchaseDate(form.getPurchaseDate());
        asset.setPurchasePrice(form.getPurchasePrice());
        asset.setFundingSource(trimToNull(form.getFundingSource()));
        asset.setWarrantyUntil(form.getWarrantyUntil());
        asset.setConditionLevel(form.getConditionLevel() != null ? form.getConditionLevel() : ConditionLevel.GOOD);
        asset.setNote(trimToNull(form.getNote()));
    }

    private void validateDates(AssetForm form) {
        if (form.getPurchaseDate() != null && form.getWarrantyUntil() != null
                && form.getWarrantyUntil().isBefore(form.getPurchaseDate())) {
            throw new BusinessException("Ngày hết bảo hành không được nhỏ hơn ngày mua.");
        }
    }

    private Category resolveCategory(Long categoryId) {
        if (categoryId == null) {
            throw new BusinessException("Vui lòng chọn loại thiết bị.");
        }
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new BusinessException("Loại thiết bị được chọn không tồn tại."));
    }

    private Location resolveLocation(Long locationId) {
        if (locationId == null) {
            return null;
        }
        return locationRepository.findById(locationId)
                .orElseThrow(() -> new BusinessException("Vị trí được chọn không tồn tại."));
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String shortToken(String token) {
        return token != null && token.length() >= 8 ? token.substring(0, 8) + "…" : String.valueOf(token);
    }
}
