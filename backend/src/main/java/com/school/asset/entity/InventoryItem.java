// backend/src/main/java/com/school/asset/entity/InventoryItem.java
package com.school.asset.entity;

import com.school.asset.entity.enums.InventoryResult;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "inventory_items",
        uniqueConstraints = @UniqueConstraint(name = "uq_inventory_item_session_asset", columnNames = {"session_id", "asset_id"}))
public class InventoryItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private InventorySession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    /** Location registered in the system when the line was created. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registered_location_id")
    private Location registeredLocation;

    /** True if the asset was expected at the session location (snapshot at session start). */
    @Column(name = "expected", nullable = false)
    private boolean expected = true;

    @Column(name = "scanned", nullable = false)
    private boolean scanned = false;

    @Column(name = "scanned_at")
    private LocalDateTime scannedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scanned_by_id")
    private User scannedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false, length = 20)
    private InventoryResult result = InventoryResult.PENDING;

    @Column(name = "note", length = 500)
    private String note;
}
