// backend/src/main/java/com/school/asset/repository/ProcurementRequestRepository.java
package com.school.asset.repository;

import com.school.asset.entity.ProcurementRequest;
import com.school.asset.entity.enums.ProcurementStatus;
import com.school.asset.entity.enums.ProcurementType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProcurementRequestRepository extends JpaRepository<ProcurementRequest, Long> {

    @EntityGraph(attributePaths = {"asset", "category", "requestedBy", "reviewedBy"})
    Optional<ProcurementRequest> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"asset", "category", "requestedBy", "reviewedBy"})
    Page<ProcurementRequest> findByStatusOrderByCreatedAtDesc(ProcurementStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"asset", "category", "requestedBy", "reviewedBy"})
    Page<ProcurementRequest> findAllByOrderByCreatedAtDesc(Pageable pageable);

    long countByStatus(ProcurementStatus status);

    boolean existsByAssetIdAndTypeAndStatus(Long assetId, ProcurementType type, ProcurementStatus status);
}
