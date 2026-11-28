// backend/src/main/java/com/school/asset/repository/LoanRepository.java
package com.school.asset.repository;

import com.school.asset.entity.Loan;
import com.school.asset.entity.enums.LoanStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    @EntityGraph(attributePaths = {
            "asset", "asset.category", "asset.location",
            "borrower", "borrower.department", "issuedBy", "receivedBy"
    })
    Optional<Loan> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {
            "asset", "asset.category", "asset.location",
            "borrower", "borrower.department", "issuedBy"
    })
    Optional<Loan> findFirstByAssetIdAndReturnedAtIsNull(Long assetId);

    boolean existsByAssetIdAndReturnedAtIsNull(Long assetId);

    boolean existsByBorrowerIdAndStatus(Long borrowerId, LoanStatus status);

    boolean existsByBorrowerIdAndReturnedAtIsNullAndDueDateBefore(Long borrowerId, LocalDate today);

    long countByStatus(LoanStatus status);

    long countByReturnedAtIsNull();

    long countByReturnedAtIsNullAndDueDateBefore(LocalDate today);

    long countByBorrowerIdAndReturnedAtIsNull(Long borrowerId);

    @EntityGraph(attributePaths = {
            "asset", "asset.category",
            "borrower", "borrower.department", "issuedBy", "receivedBy"
    })
    List<Loan> findByAssetIdOrderByIssuedAtDesc(Long assetId);

    @EntityGraph(attributePaths = {
            "asset", "asset.category", "asset.location",
            "borrower", "borrower.department", "issuedBy"
    })
    List<Loan> findByBorrowerIdAndReturnedAtIsNullOrderByDueDateAsc(Long borrowerId);

    @EntityGraph(attributePaths = {
            "asset", "asset.category", "asset.location",
            "borrower", "borrower.department", "issuedBy", "receivedBy"
    })
    Page<Loan> findByBorrowerIdOrderByIssuedAtDesc(Long borrowerId, Pageable pageable);

    @EntityGraph(attributePaths = {"asset", "asset.category", "borrower", "borrower.department"})
    List<Loan> findByStatusAndDueDate(LoanStatus status, LocalDate dueDate);

    @EntityGraph(attributePaths = {"asset", "asset.category", "borrower", "borrower.department"})
    List<Loan> findByStatusAndDueDateBefore(LoanStatus status, LocalDate date);

    @EntityGraph(attributePaths = {"asset", "asset.category", "borrower", "borrower.department", "issuedBy"})
    List<Loan> findByStatusOrderByDueDateAsc(LoanStatus status);

    @EntityGraph(attributePaths = {
            "asset", "asset.category", "asset.location",
            "borrower", "borrower.department", "issuedBy"
    })
    @Query("""
            SELECT l FROM Loan l
            WHERE l.returnedAt IS NULL
              AND (l.status = :overdueStatus OR l.dueDate < :today)
            ORDER BY l.dueDate ASC
            """)
    List<Loan> findAllOverdueLoans(@Param("overdueStatus") LoanStatus overdueStatus,
                                   @Param("today") LocalDate today);

    @EntityGraph(attributePaths = {
            "asset", "asset.category",
            "borrower", "borrower.department", "issuedBy", "receivedBy"
    })
    @Query("""
            SELECT l FROM Loan l
            JOIN l.asset a
            JOIN l.borrower b
            WHERE (:keyword IS NULL OR :keyword = ''
                   OR LOWER(a.assetCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(a.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(b.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(b.username) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:status IS NULL OR l.status = :status)
              AND (:borrowerId IS NULL OR b.id = :borrowerId)
            """)
    Page<Loan> searchLoans(@Param("keyword") String keyword,
                           @Param("status") LoanStatus status,
                           @Param("borrowerId") Long borrowerId,
                           Pageable pageable);

    long countByAssetIdAndIssuedAtAfter(Long assetId, LocalDateTime since);

    long countByAssetIdAndReturnedAtAfterAndLateDaysGreaterThan(Long assetId, LocalDateTime since, int minLateDays);

    Optional<Loan> findFirstByAssetIdAndReturnedAtIsNotNullOrderByReturnedAtDesc(Long assetId);

    List<Loan> findByAssetIdAndReturnedAtIsNotNull(Long assetId);

    @EntityGraph(attributePaths = {"asset", "asset.category", "borrower", "borrower.department", "issuedBy", "receivedBy"})
    List<Loan> findByIssuedAtBetweenOrderByIssuedAtDesc(LocalDateTime from, LocalDateTime to);

    @Query("""
            SELECT YEAR(l.issuedAt), MONTH(l.issuedAt), COUNT(l)
            FROM Loan l
            WHERE l.issuedAt >= :since
            GROUP BY YEAR(l.issuedAt), MONTH(l.issuedAt)
            ORDER BY YEAR(l.issuedAt), MONTH(l.issuedAt)
            """)
    List<Object[]> countMonthlyLoansSince(@Param("since") LocalDateTime since);

    @Query("""
            SELECT u.id, u.fullName, COALESCE(d.name, ''), COUNT(l), COALESCE(SUM(l.lateDays), 0)
            FROM Loan l
            JOIN l.borrower u
            LEFT JOIN u.department d
            WHERE l.lateDays IS NOT NULL AND l.lateDays > 0
            GROUP BY u.id, u.fullName, d.name
            ORDER BY COUNT(l) DESC, SUM(l.lateDays) DESC
            """)
    List<Object[]> findTopLateBorrowers(Pageable pageable);
}
