// backend/src/main/java/com/school/asset/entity/Asset.java
package com.school.asset.entity;

import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.HealthLevel;
import com.school.asset.entity.enums.PredictionSource;
import com.school.asset.entity.enums.RiskLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "assets")
public class Asset extends BaseEntity {

    @Column(name = "asset_code", nullable = false, unique = true, length = 30)
    private String assetCode;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "location_id")
    private Location location;

    @Column(name = "brand", length = 100)
    private String brand;

    @Column(name = "model", length = 100)
    private String model;

    @Column(name = "serial_number", length = 100)
    private String serialNumber;

    @Column(name = "purchase_date")
    private LocalDate purchaseDate;

    @Column(name = "purchase_price", precision = 18, scale = 2)
    private BigDecimal purchasePrice;

    @Column(name = "funding_source", length = 150)
    private String fundingSource;

    @Column(name = "warranty_until")
    private LocalDate warrantyUntil;

    /** Random UUID encoded in the QR label: https://{host}/scan/{qrToken}. Never expose the numeric id. */
    @Column(name = "qr_token", nullable = false, unique = true, length = 36)
    private String qrToken;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AssetStatus status = AssetStatus.AVAILABLE;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition_level", nullable = false, length = 20)
    private ConditionLevel conditionLevel = ConditionLevel.GOOD;

    @Column(name = "health_score")
    private Integer healthScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "health_level", length = 30)
    private HealthLevel healthLevel;

    @Column(name = "health_updated_at")
    private LocalDateTime healthUpdatedAt;

    /** Probability of failure in the next 30 days (0..1), from the AI service or rule-based fallback. */
    @Column(name = "failure_probability", precision = 5, scale = 4)
    private BigDecimal failureProbability;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", length = 10)
    private RiskLevel riskLevel;

    /** Top factors as a JSON array string, e.g. ["Tuổi thiết bị cao","Sửa chữa nhiều lần"]. */
    @Column(name = "risk_factors", length = 2000)
    private String riskFactors;

    @Enumerated(EnumType.STRING)
    @Column(name = "prediction_source", length = 10)
    private PredictionSource predictionSource;

    @Column(name = "prediction_updated_at")
    private LocalDateTime predictionUpdatedAt;

    @Column(name = "image_url", length = 300)
    private String imageUrl;

    @Column(name = "note", length = 1000)
    private String note;

    @Column(name = "deleted", nullable = false)
    private boolean deleted = false;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    /** Optimistic lock: prevents two managers issuing the same asset concurrently. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** True if the asset can be issued right now (status AVAILABLE and category loanable). */
    public boolean isIssuable() {
        return !deleted
                && status == AssetStatus.AVAILABLE
                && category != null
                && category.isLoanable();
    }

    /** Age in fractional years, based on purchase date (0 if unknown). */
    public double ageInYears(LocalDate today) {
        if (purchaseDate == null || purchaseDate.isAfter(today)) {
            return 0d;
        }
        Period p = Period.between(purchaseDate, today);
        return p.getYears() + p.getMonths() / 12.0 + p.getDays() / 365.0;
    }

    public boolean isUnderWarranty(LocalDate today) {
        return warrantyUntil != null && !warrantyUntil.isBefore(today);
    }

    public void markDeleted(LocalDateTime when) {
        this.deleted = true;
        this.deletedAt = when;
    }
}
