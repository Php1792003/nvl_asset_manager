// backend/src/main/java/com/school/asset/repository/UserRepository.java
package com.school.asset.repository;

import com.school.asset.entity.User;
import com.school.asset.entity.enums.ApprovalStatus;
import com.school.asset.entity.enums.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    @EntityGraph(attributePaths = "department")
    Optional<User> findByUsername(String username);

    @EntityGraph(attributePaths = "department")
    Optional<User> findByUsernameIgnoreCase(String username);

    @EntityGraph(attributePaths = "department")
    Optional<User> findByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = "department")
    Optional<User> findWithDepartmentById(Long id);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    List<User> findByRoleAndEnabledTrue(Role role);

    List<User> findByRoleInAndEnabledTrue(Collection<Role> roles);

    @EntityGraph(attributePaths = "department")
    List<User> findByEnabledTrueOrderByFullNameAsc();

    long countByRoleAndEnabledTrue(Role role);

    long countByApprovalStatus(ApprovalStatus approvalStatus);

    long countByDepartmentId(Long departmentId);

    @EntityGraph(attributePaths = "department")
    @Query("""
            SELECT u FROM User u
            LEFT JOIN u.department d
            WHERE u.enabled = true
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(d.name, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY u.fullName ASC
            """)
    List<User> searchActiveUsers(@Param("keyword") String keyword, Pageable pageable);

    @EntityGraph(attributePaths = "department")
    @Query("""
            SELECT u FROM User u
            LEFT JOIN u.department d
            WHERE (:keyword IS NULL OR :keyword = ''
                   OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(u.email, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(u.campus, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(u.teachingSubject, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(d.name, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:role IS NULL OR u.role = :role)
              AND (:enabled IS NULL OR u.enabled = :enabled)
              AND (:approvalStatus IS NULL OR u.approvalStatus = :approvalStatus)
            """)
    Page<User> searchUsers(@Param("keyword") String keyword,
                           @Param("role") Role role,
                           @Param("enabled") Boolean enabled,
                           @Param("approvalStatus") ApprovalStatus approvalStatus,
                           Pageable pageable);
}
