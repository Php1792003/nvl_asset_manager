// backend/src/main/java/com/school/asset/entity/MaintenanceRecord.java
package com.school.asset.entity;

import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.MaintenanceStatus;
import com.school.asset.entity.enums.MaintenanceType;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "maintenance_records")
public class MaintenanceRecord extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "damage_report_id")
    private DamageReport damageReport;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private MaintenanceType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private MaintenanceStatus status = MaintenanceStatus.IN_PROGRESS;

    @Column(name = "description", nullable = false, length = 1000)
    private String description;

    @Column(name = "cost", precision = 18, scale = 2)
    private BigDecimal cost;

    /** Start date of the maintenance work. */
    @Column(name = "performed_at", nullable = false)
    private LocalDateTime performedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    /** Technician or vendor name (free text). */
    @Column(name = "performed_by", length = 150)
    private String performedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "result_condition", length = 20)
    private ConditionLevel resultCondition;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recorded_by_id")
    private User recordedBy;

    public boolean isCompleted() {
        return status == MaintenanceStatus.COMPLETED;
    }
}
