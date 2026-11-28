// backend/src/main/java/com/school/asset/entity/Category.java
package com.school.asset.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "categories")
public class Category extends BaseEntity {

    @Column(name = "name", nullable = false, unique = true, length = 100)
    private String name;

    @Column(name = "default_lifespan_years", nullable = false)
    private Integer defaultLifespanYears = 5;

    @Column(name = "default_loan_days", nullable = false)
    private Integer defaultLoanDays = 7;

    @Column(name = "is_loanable", nullable = false)
    private boolean loanable = true;

    @Column(name = "estimated_replacement_cost", precision = 18, scale = 2)
    private BigDecimal estimatedReplacementCost;

    @Column(name = "description", length = 500)
    private String description;
}
