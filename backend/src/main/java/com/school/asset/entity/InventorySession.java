// backend/src/main/java/com/school/asset/entity/InventorySession.java
package com.school.asset.entity;

import com.school.asset.entity.enums.InventoryStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "inventory_sessions")
public class InventorySession extends BaseEntity {

    /** Human readable code, e.g. KK-2026-0001. */
    @Column(name = "code", nullable = false, unique = true, length = 30)
    private String code;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "location_id", nullable = false)
    private Location location;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private InventoryStatus status = InventoryStatus.IN_PROGRESS;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "started_by_id", nullable = false)
    private User startedBy;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "note", length = 1000)
    private String note;

    @Column(name = "expected_count", nullable = false)
    private int expectedCount = 0;

    @Column(name = "present_count", nullable = false)
    private int presentCount = 0;

    @Column(name = "missing_count", nullable = false)
    private int missingCount = 0;

    @Column(name = "extra_count", nullable = false)
    private int extraCount = 0;

    @Column(name = "wrong_location_count", nullable = false)
    private int wrongLocationCount = 0;

    public boolean isInProgress() {
        return status == InventoryStatus.IN_PROGRESS;
    }
}
