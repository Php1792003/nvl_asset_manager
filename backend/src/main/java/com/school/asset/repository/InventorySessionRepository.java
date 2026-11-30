// backend/src/main/java/com/school/asset/repository/InventorySessionRepository.java
package com.school.asset.repository;

import com.school.asset.entity.InventorySession;
import com.school.asset.entity.enums.InventoryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InventorySessionRepository extends JpaRepository<InventorySession, Long> {

    @EntityGraph(attributePaths = {"location", "startedBy"})
    Optional<InventorySession> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"location", "startedBy"})
    Page<InventorySession> findAllByOrderByStartedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"location", "startedBy"})
    List<InventorySession> findByStatusOrderByStartedAtDesc(InventoryStatus status);

    boolean existsByLocationId(Long locationId);

    boolean existsByLocationIdAndStatus(Long locationId, InventoryStatus status);

    long countByStatus(InventoryStatus status);
}
