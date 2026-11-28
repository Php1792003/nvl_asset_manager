// backend/src/main/java/com/school/asset/repository/MaintenanceRecordRepository.java
package com.school.asset.repository;

import com.school.asset.entity.MaintenanceRecord;
import com.school.asset.entity.enums.MaintenanceStatus;
import com.school.asset.entity.enums.MaintenanceType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, Long> {

    @EntityGraph(attributePaths = {"asset", "asset.category", "damageReport", "recordedBy"})
    Optional<MaintenanceRecord> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"asset", "recordedBy"})
    List<MaintenanceRecord> findByAssetIdOrderByPerformedAtDesc(Long assetId);

    @EntityGraph(attributePaths = {"asset", "asset.category", "recordedBy"})
    Page<MaintenanceRecord> findByStatusOrderByPerformedAtDesc(MaintenanceStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"asset", "asset.category", "recordedBy"})
    Page<MaintenanceRecord> findAllByOrderByPerformedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"asset", "asset.category", "recordedBy"})
    List<MaintenanceRecord> findByPerformedAtBetweenOrderByPerformedAtDesc(LocalDateTime from, LocalDateTime to);

    long countByAssetIdAndTypeAndPerformedAtAfter(Long assetId, MaintenanceType type, LocalDateTime since);

    long countByAssetIdAndPerformedAtAfter(Long assetId, LocalDateTime since);

    long countByStatus(MaintenanceStatus status);

    @Query("SELECT COALESCE(SUM(m.cost), 0) FROM MaintenanceRecord m WHERE m.performedAt >= :since")
    BigDecimal sumCostSince(@Param("since") LocalDateTime since);

    @Query("SELECT COALESCE(SUM(m.cost), 0) FROM MaintenanceRecord m WHERE m.asset.id = :assetId")
    BigDecimal sumCostByAssetId(@Param("assetId") Long assetId);

    @Query("""
            SELECT a.id, a.assetCode, a.name, COUNT(m)
            FROM MaintenanceRecord m
            JOIN m.asset a
            WHERE a.deleted = false AND m.type = :type
            GROUP BY a.id, a.assetCode, a.name
            ORDER BY COUNT(m) DESC
            """)
    List<Object[]> findTopMaintenanceAssets(@Param("type") MaintenanceType type, Pageable pageable);
}
