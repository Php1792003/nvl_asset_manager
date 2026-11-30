// backend/src/main/java/com/school/asset/repository/InventoryItemRepository.java
package com.school.asset.repository;

import com.school.asset.entity.InventoryItem;
import com.school.asset.entity.enums.InventoryResult;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, Long> {

    @EntityGraph(attributePaths = {"asset", "asset.category", "asset.location", "registeredLocation", "scannedBy"})
    @Query("""
            SELECT i FROM InventoryItem i
            JOIN i.asset a
            WHERE i.session.id = :sessionId
            ORDER BY i.result ASC, a.assetCode ASC
            """)
    List<InventoryItem> findBySessionIdOrdered(@Param("sessionId") Long sessionId);

    @EntityGraph(attributePaths = {"asset", "asset.category", "asset.location", "registeredLocation", "scannedBy"})
    @Query("""
            SELECT i FROM InventoryItem i
            JOIN i.asset a
            WHERE i.session.id = :sessionId AND i.result = :result
            ORDER BY a.assetCode ASC
            """)
    List<InventoryItem> findBySessionIdAndResultOrdered(@Param("sessionId") Long sessionId,
                                                        @Param("result") InventoryResult result);

    @EntityGraph(attributePaths = {"asset", "asset.category", "asset.location", "registeredLocation", "scannedBy"})
    Optional<InventoryItem> findBySessionIdAndAssetId(Long sessionId, Long assetId);

    long countBySessionIdAndExpectedTrue(Long sessionId);

    long countBySessionIdAndResult(Long sessionId, InventoryResult result);

    boolean existsByRegisteredLocationId(Long locationId);
}
