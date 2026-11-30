// backend/src/main/java/com/school/asset/repository/AssetRepository.java
package com.school.asset.repository;

import com.school.asset.entity.Asset;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.HealthLevel;
import com.school.asset.entity.enums.RiskLevel;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AssetRepository extends JpaRepository<Asset, Long>, JpaSpecificationExecutor<Asset> {

    @Override
    @EntityGraph(attributePaths = {"category", "location"})
    Page<Asset> findAll(Specification<Asset> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"category", "location"})
    Optional<Asset> findByIdAndDeletedFalse(Long id);

    @EntityGraph(attributePaths = {"category", "location"})
    Optional<Asset> findByAssetCodeIgnoreCaseAndDeletedFalse(String assetCode);

    @EntityGraph(attributePaths = {"category", "location"})
    Optional<Asset> findByQrTokenAndDeletedFalse(String qrToken);

    @EntityGraph(attributePaths = {"category", "location"})
    Optional<Asset> findByQrToken(String qrToken);

    @EntityGraph(attributePaths = {"category", "location"})
    Optional<Asset> findByAssetCodeIgnoreCase(String assetCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT a FROM Asset a
            JOIN FETCH a.category
            LEFT JOIN FETCH a.location
            WHERE a.id = :id AND a.deleted = false
            """)
    Optional<Asset> findByIdForUpdate(@Param("id") Long id);

    boolean existsByAssetCodeIgnoreCase(String assetCode);

    boolean existsByQrToken(String qrToken);

    @EntityGraph(attributePaths = {"category", "location"})
    List<Asset> findByIdInAndDeletedFalseOrderByAssetCodeAsc(Collection<Long> ids);

    @EntityGraph(attributePaths = {"category", "location"})
    List<Asset> findByDeletedFalseOrderByAssetCodeAsc();

    @EntityGraph(attributePaths = {"category", "location"})
    List<Asset> findByDeletedFalseAndStatusNotOrderByAssetCodeAsc(AssetStatus excludedStatus);

    @EntityGraph(attributePaths = {"category", "location"})
    List<Asset> findByLocationIdAndDeletedFalseAndStatusNotOrderByAssetCodeAsc(Long locationId, AssetStatus excludedStatus);

    @EntityGraph(attributePaths = {"category", "location"})
    List<Asset> findByHealthLevelInAndDeletedFalseOrderByHealthScoreAsc(Collection<HealthLevel> levels);

    @EntityGraph(attributePaths = {"category", "location"})
    @Query("""
            SELECT a FROM Asset a
            WHERE a.deleted = false
              AND a.status <> :retiredStatus
              AND (a.healthLevel IN :healthLevels OR a.riskLevel = :highRisk)
            ORDER BY COALESCE(a.healthScore, 100) ASC, COALESCE(a.failureProbability, 0) DESC
            """)
    List<Asset> findAttentionAssets(@Param("retiredStatus") AssetStatus retiredStatus,
                                    @Param("healthLevels") Collection<HealthLevel> healthLevels,
                                    @Param("highRisk") RiskLevel highRisk);

    long countByDeletedFalse();

    long countByDeletedFalseAndStatus(AssetStatus status);

    long countByCategoryIdAndDeletedFalse(Long categoryId);

    long countByLocationIdAndDeletedFalse(Long locationId);

    boolean existsByLocationId(Long locationId);

    @Query("""
            SELECT a.location.id, COUNT(a)
            FROM Asset a
            WHERE a.deleted = false AND a.location IS NOT NULL
            GROUP BY a.location.id
            """)
    List<Object[]> countActiveAssetsByLocationId();

    @Query("""
            SELECT a.status, COUNT(a)
            FROM Asset a
            WHERE a.deleted = false
            GROUP BY a.status
            """)
    List<Object[]> countGroupByStatus();

    @Query("""
            SELECT c.name, COUNT(a)
            FROM Asset a
            JOIN a.category c
            WHERE a.deleted = false
            GROUP BY c.name
            ORDER BY COUNT(a) DESC
            """)
    List<Object[]> countGroupByCategory();

    @Query("""
            SELECT a.healthLevel, COUNT(a)
            FROM Asset a
            WHERE a.deleted = false AND a.healthLevel IS NOT NULL
            GROUP BY a.healthLevel
            """)
    List<Object[]> countGroupByHealthLevel();

    @Query("SELECT COALESCE(SUM(a.purchasePrice), 0) FROM Asset a WHERE a.deleted = false")
    BigDecimal sumPurchasePriceActive();
}
