// backend/src/main/java/com/school/asset/repository/NotificationRepository.java
package com.school.asset.repository;

import com.school.asset.entity.Notification;
import com.school.asset.entity.enums.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    long countByUserIdAndReadFlagFalse(Long userId);

    List<Notification> findTop10ByUserIdOrderByCreatedAtDesc(Long userId);

    Page<Notification> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Page<Notification> findByUserIdAndReadFlagFalseOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<Notification> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserIdAndLoanIdAndTypeAndCreatedAtBetween(Long userId,
                                                              Long loanId,
                                                              NotificationType type,
                                                              LocalDateTime start,
                                                              LocalDateTime end);

    Optional<Notification> findFirstByUserIdAndLoanIdAndTypeOrderByCreatedAtDesc(Long userId,
                                                                                 Long loanId,
                                                                                 NotificationType type);

    @Modifying
    @Query("""
            UPDATE Notification n
            SET n.readFlag = true, n.readAt = :readAt
            WHERE n.user.id = :userId AND n.readFlag = false
            """)
    int markAllReadByUserId(@Param("userId") Long userId, @Param("readAt") LocalDateTime readAt);
}
