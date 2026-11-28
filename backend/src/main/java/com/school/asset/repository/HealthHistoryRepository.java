// backend/src/main/java/com/school/asset/repository/HealthHistoryRepository.java
package com.school.asset.repository;

import com.school.asset.entity.HealthHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HealthHistoryRepository extends JpaRepository<HealthHistory, Long> {

    List<HealthHistory> findByAssetIdOrderByComputedAtAsc(Long assetId);

    List<HealthHistory> findTop20ByAssetIdOrderByComputedAtDesc(Long assetId);

    Optional<HealthHistory> findFirstByAssetIdOrderByComputedAtDesc(Long assetId);

    void deleteByAssetId(Long assetId);
}
