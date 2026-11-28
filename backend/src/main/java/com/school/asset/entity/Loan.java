// backend/src/main/java/com/school/asset/entity/Loan.java
package com.school.asset.entity;

import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.LoanStatus;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "loans")
public class Loan extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "borrower_id", nullable = false)
    private User borrower;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "issued_by_id", nullable = false)
    private User issuedBy;

    @Column(name = "issued_at", nullable = false)
    private LocalDateTime issuedAt;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "returned_at")
    private LocalDateTime returnedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "received_by_id")
    private User receivedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private LoanStatus status = LoanStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition_on_issue", nullable = false, length = 20)
    private ConditionLevel conditionOnIssue;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition_on_return", length = 20)
    private ConditionLevel conditionOnReturn;

    @Column(name = "return_note", length = 1000)
    private String returnNote;

    @Column(name = "return_image_url", length = 300)
    private String returnImageUrl;

    @Column(name = "purpose", length = 500)
    private String purpose;

    @Column(name = "extended_count", nullable = false)
    private int extendedCount = 0;

    /** Number of days returned after the due date (0 when on time, null while open). */
    @Column(name = "late_days")
    private Integer lateDays;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** Loan not yet returned (ACTIVE or OVERDUE). */
    public boolean isOpen() {
        return returnedAt == null;
    }

    /** Days past due as of {@code today}; 0 if returned or not yet due. */
    public long overdueDaysAt(LocalDate today) {
        if (returnedAt != null || dueDate == null || !today.isAfter(dueDate)) {
            return 0L;
        }
        return ChronoUnit.DAYS.between(dueDate, today);
    }

    /** Days left until due as of {@code today} (negative if overdue). */
    public long daysUntilDue(LocalDate today) {
        return dueDate == null ? 0L : ChronoUnit.DAYS.between(today, dueDate);
    }

    public boolean isLateReturn() {
        return lateDays != null && lateDays > 0;
    }
}
