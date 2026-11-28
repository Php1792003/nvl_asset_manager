// backend/src/main/java/com/school/asset/entity/HealthHistory.java
package com.school.asset.entity;

import com.school.asset.entity.enums.HealthLevel;
import com.school.asset.entity.enums.PredictionSource;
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
@Table(name = "health_history")
public class HealthHistory extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Column(name = "score", nullable = false)
    private Integer score;

    @Enumerated(EnumType.STRING)
    @Column(name = "level", nullable = false, length = 30)
    private HealthLevel level;

    @Column(name = "failure_probability", precision = 5, scale = 4)
    private BigDecimal failureProbability;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 10)
    private PredictionSource source = PredictionSource.RULE;

    @Column(name = "computed_at", nullable = false)
    private LocalDateTime computedAt;
}
