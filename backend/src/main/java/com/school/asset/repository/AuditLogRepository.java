// backend/src/main/java/com/school/asset/repository/AuditLogRepository.java
package com.school.asset.repository;

import com.school.asset.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @EntityGraph(attributePaths = "user")
    Page<AuditLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = "user")
    List<AuditLog> findByEntityAndEntityIdOrderByCreatedAtDesc(String entity, Long entityId);

    @EntityGraph(attributePaths = "user")
    Page<AuditLog> findByEntityOrderByCreatedAtDesc(String entity, Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<AuditLog> findByActionOrderByCreatedAtDesc(String action, Pageable pageable);

    @EntityGraph(attributePaths = "user")
    List<AuditLog> findTop20ByOrderByCreatedAtDesc();
}
