// backend/src/main/java/com/school/asset/repository/DamageReportRepository.java
package com.school.asset.repository;

import com.school.asset.entity.DamageReport;
import com.school.asset.entity.enums.DamageStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DamageReportRepository extends JpaRepository<DamageReport, Long> {

    @EntityGraph(attributePaths = {
            "asset", "asset.category", "asset.location",
            "reportedBy", "handledBy", "loan"
    })
    Optional<DamageReport> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"asset", "reportedBy", "handledBy"})
    List<DamageReport> findByAssetIdOrderByCreatedAtDesc(Long assetId);

    @EntityGraph(attributePaths = {"asset", "reportedBy", "handledBy"})
    Optional<DamageReport> findFirstByLoanIdOrderByCreatedAtDesc(Long loanId);

    @EntityGraph(attributePaths = {"asset", "asset.category", "reportedBy", "handledBy"})
    Page<DamageReport> findByStatusOrderByCreatedAtDesc(DamageStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"asset", "asset.category", "reportedBy", "handledBy"})
    Page<DamageReport> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"asset", "reportedBy", "handledBy"})
    List<DamageReport> findByReportedByIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"asset", "reportedBy"})
    List<DamageReport> findByStatusInOrderByCreatedAtDesc(Collection<DamageStatus> statuses);

    @EntityGraph(attributePaths = {"asset", "reportedBy"})
    List<DamageReport> findByAssetIdAndStatusInOrderByCreatedAtDesc(Long assetId, Collection<DamageStatus> statuses);

    boolean existsByAssetIdAndStatusIn(Long assetId, Collection<DamageStatus> statuses);

    long countByAssetIdAndCreatedAtAfter(Long assetId, LocalDateTime since);

    long countByStatus(DamageStatus status);

    long countByStatusIn(Collection<DamageStatus> statuses);

    @Query("""
            SELECT a.id, a.assetCode, a.name, COUNT(dr)
            FROM DamageReport dr
            JOIN dr.asset a
            WHERE a.deleted = false
            GROUP BY a.id, a.assetCode, a.name
            ORDER BY COUNT(dr) DESC
            """)
    List<Object[]> findTopDamagedAssets(Pageable pageable);
}
