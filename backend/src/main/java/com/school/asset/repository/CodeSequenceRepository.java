// backend/src/main/java/com/school/asset/repository/CodeSequenceRepository.java
package com.school.asset.repository;

import com.school.asset.entity.CodeSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CodeSequenceRepository extends JpaRepository<CodeSequence, Long> {

    Optional<CodeSequence> findBySeqName(String seqName);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM CodeSequence s WHERE s.seqName = :seqName")
    Optional<CodeSequence> findBySeqNameForUpdate(@Param("seqName") String seqName);
}
