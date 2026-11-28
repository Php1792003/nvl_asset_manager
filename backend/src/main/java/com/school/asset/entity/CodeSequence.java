// backend/src/main/java/com/school/asset/entity/CodeSequence.java
package com.school.asset.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Named counters used to generate human readable codes (e.g. ASSET_2026 -> TB-2026-00041).
 * Always read with a pessimistic lock before incrementing.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "code_sequences")
public class CodeSequence extends BaseEntity {

    @Column(name = "seq_name", nullable = false, unique = true, length = 50)
    private String seqName;

    @Column(name = "current_value", nullable = false)
    private Long currentValue = 0L;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public CodeSequence(String seqName) {
        this.seqName = seqName;
        this.currentValue = 0L;
    }

    public long next() {
        currentValue = (currentValue == null ? 0L : currentValue) + 1;
        return currentValue;
    }
}
