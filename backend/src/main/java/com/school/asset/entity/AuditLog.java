// backend/src/main/java/com/school/asset/entity/AuditLog.java
package com.school.asset.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "audit_logs")
public class AuditLog extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    /** Snapshot of the username so the log stays readable even if the user is renamed. */
    @Column(name = "username", length = 50)
    private String username;

    /** E.g. ISSUE_LOAN, RETURN_LOAN, CREATE_ASSET, UPDATE_ASSET, DELETE_ASSET, REGENERATE_QR. */
    @Column(name = "action", nullable = false, length = 50)
    private String action;

    /** Entity name, e.g. ASSET, LOAN, USER. */
    @Column(name = "entity", nullable = false, length = 50)
    private String entity;

    @Column(name = "entity_id")
    private Long entityId;

    @Column(name = "detail", length = 2000)
    private String detail;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;
}
