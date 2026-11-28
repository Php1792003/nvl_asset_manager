// backend/src/main/java/com/school/asset/repository/LoanExtensionRequestRepository.java
package com.school.asset.repository;

import com.school.asset.entity.LoanExtensionRequest;
import com.school.asset.entity.enums.ExtensionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LoanExtensionRequestRepository extends JpaRepository<LoanExtensionRequest, Long> {

    @EntityGraph(attributePaths = {
            "loan", "loan.asset", "loan.borrower", "loan.borrower.department",
            "requestedBy", "reviewedBy"
    })
    Optional<LoanExtensionRequest> findWithDetailsById(Long id);

    boolean existsByLoanIdAndStatus(Long loanId, ExtensionStatus status);

    @EntityGraph(attributePaths = {
            "loan", "loan.asset", "loan.borrower", "loan.borrower.department",
            "requestedBy", "reviewedBy"
    })
    List<LoanExtensionRequest> findByStatusOrderByCreatedAtAsc(ExtensionStatus status);

    @EntityGraph(attributePaths = {
            "loan", "loan.asset", "loan.borrower", "loan.borrower.department",
            "requestedBy", "reviewedBy"
    })
    Page<LoanExtensionRequest> findByStatusOrderByCreatedAtDesc(ExtensionStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {
            "loan", "loan.asset", "loan.borrower", "loan.borrower.department",
            "requestedBy", "reviewedBy"
    })
    Page<LoanExtensionRequest> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"loan", "loan.asset", "requestedBy", "reviewedBy"})
    List<LoanExtensionRequest> findByLoanIdOrderByCreatedAtDesc(Long loanId);

    @EntityGraph(attributePaths = {"loan", "loan.asset", "reviewedBy"})
    List<LoanExtensionRequest> findByRequestedByIdOrderByCreatedAtDesc(Long userId);

    long countByStatus(ExtensionStatus status);
}
