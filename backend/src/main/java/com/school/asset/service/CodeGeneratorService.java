// backend/src/main/java/com/school/asset/service/CodeGeneratorService.java
package com.school.asset.service;

import com.school.asset.config.AppProperties;
import com.school.asset.entity.CodeSequence;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.CodeSequenceRepository;
import com.school.asset.util.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Generates sequential business codes (TB-YYYY-00001, KK-YYYY-0001) with pessimistic row locking
 * and unpredictable UUID tokens for QR codes.
 */
@Service
@RequiredArgsConstructor
public class CodeGeneratorService {

    private final CodeSequenceRepository codeSequenceRepository;
    private final AssetRepository assetRepository;
    private final AppProperties appProperties;

    /**
     * Generates the next unique asset code following {@code TB-{year}-{5-digit-sequence}}.
     */
    @Transactional
    public String nextAssetCode() {
        int year = AppConstants.today().getYear();
        String seqName = AppConstants.ASSET_SEQUENCE_PREFIX + year;
        String prefix = appProperties.getAsset().getCodePrefix();

        CodeSequence seq = lockOrCreateSequence(seqName);
        String candidate;
        do {
            long val = seq.next();
            candidate = String.format("%s-%d-%05d", prefix, year, val);
        } while (assetRepository.existsByAssetCodeIgnoreCase(candidate));

        codeSequenceRepository.save(seq);
        return candidate;
    }

    /**
     * Generates the next inventory session code following {@code KK-{year}-{4-digit-sequence}}.
     */
    @Transactional
    public String nextInventoryCode() {
        int year = AppConstants.today().getYear();
        String seqName = AppConstants.INVENTORY_SEQUENCE_PREFIX + year;
        CodeSequence seq = lockOrCreateSequence(seqName);
        long val = seq.next();
        codeSequenceRepository.save(seq);
        return String.format("KK-%d-%04d", year, val);
    }

    /**
     * Generates a random UUID token guaranteed unique in {@code assets.qr_token}.
     */
    @Transactional(readOnly = true)
    public String nextQrToken() {
        String token;
        do {
            token = UUID.randomUUID().toString();
        } while (assetRepository.existsByQrToken(token));
        return token;
    }

    private CodeSequence lockOrCreateSequence(String seqName) {
        return codeSequenceRepository.findBySeqNameForUpdate(seqName)
                .orElseGet(() -> codeSequenceRepository.saveAndFlush(new CodeSequence(seqName)));
    }
}
