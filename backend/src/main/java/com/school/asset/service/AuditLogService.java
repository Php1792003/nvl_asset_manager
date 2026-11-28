// backend/src/main/java/com/school/asset/service/AuditLogService.java
package com.school.asset.service;

import com.school.asset.entity.AuditLog;
import com.school.asset.entity.User;
import com.school.asset.repository.AuditLogRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.CustomUserDetails;
import com.school.asset.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Records audit trails for asset, loan, QR, user and maintenance actions.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    @Transactional
    public void log(String action, String entity, Long entityId, String detail) {
        AuditLog entry = new AuditLog();
        SecurityUtils.getCurrentUser().ifPresentOrElse(
                principal -> attachPrincipal(entry, principal),
                () -> entry.setUsername("system")
        );
        entry.setAction(action);
        entry.setEntity(entity);
        entry.setEntityId(entityId);
        entry.setDetail(truncate(detail, 2000));
        entry.setIpAddress(SecurityUtils.getCurrentClientIp());
        auditLogRepository.save(entry);
    }

    @Transactional
    public void logAsUser(User actor, String action, String entity, Long entityId, String detail) {
        AuditLog entry = new AuditLog();
        entry.setUser(actor);
        entry.setUsername(actor != null ? actor.getUsername() : "system");
        entry.setAction(action);
        entry.setEntity(entity);
        entry.setEntityId(entityId);
        entry.setDetail(truncate(detail, 2000));
        entry.setIpAddress(SecurityUtils.getCurrentClientIp());
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public Page<AuditLog> findRecentLogs(Pageable pageable) {
        return auditLogRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public List<AuditLog> findEntityHistory(String entity, Long entityId) {
        return auditLogRepository.findByEntityAndEntityIdOrderByCreatedAtDesc(entity, entityId);
    }

    private void attachPrincipal(AuditLog entry, CustomUserDetails principal) {
        entry.setUsername(principal.getUsername());
        if (principal.getId() != null) {
            entry.setUser(userRepository.getReferenceById(principal.getId()));
        }
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength - 3) + "...";
    }
}
