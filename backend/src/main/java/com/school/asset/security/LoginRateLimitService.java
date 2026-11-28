// backend/src/main/java/com/school/asset/security/LoginRateLimitService.java
package com.school.asset.security;

import com.school.asset.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple in-memory login rate limiter keyed by client IP and username.
 * Locks further attempts for {@code app.security.login.lock-minutes} after
 * {@code app.security.login.max-attempts} consecutive failures.
 */
@Service
@RequiredArgsConstructor
public class LoginRateLimitService {

    private final AppProperties appProperties;
    private final ConcurrentHashMap<String, AttemptRecord> attempts = new ConcurrentHashMap<>();

    public boolean isBlocked(String ip, String username) {
        return remainingLockMinutes(ip, username) > 0;
    }

    public long remainingLockMinutes(String ip, String username) {
        String key = buildKey(ip, username);
        AttemptRecord record = attempts.get(key);
        if (record == null || record.lockedUntil == null) {
            return 0L;
        }
        Instant now = Instant.now();
        if (now.isAfter(record.lockedUntil)) {
            attempts.remove(key, record);
            return 0L;
        }
        long seconds = Duration.between(now, record.lockedUntil).getSeconds();
        return Math.max(1L, (seconds + 59) / 60);
    }

    public void recordFailure(String ip, String username) {
        int maxAttempts = Math.max(1, appProperties.getSecurity().getLogin().getMaxAttempts());
        int lockMinutes = Math.max(1, appProperties.getSecurity().getLogin().getLockMinutes());
        String key = buildKey(ip, username);
        Instant now = Instant.now();

        attempts.compute(key, (k, existing) -> {
            if (existing == null || (existing.lockedUntil != null && now.isAfter(existing.lockedUntil))) {
                int count = 1;
                Instant lock = count >= maxAttempts ? now.plus(Duration.ofMinutes(lockMinutes)) : null;
                return new AttemptRecord(count, lock);
            }
            int nextCount = existing.failedCount + 1;
            Instant lock = existing.lockedUntil;
            if (nextCount >= maxAttempts && lock == null) {
                lock = now.plus(Duration.ofMinutes(lockMinutes));
            }
            return new AttemptRecord(nextCount, lock);
        });
    }

    public void recordSuccess(String ip, String username) {
        attempts.remove(buildKey(ip, username));
    }

    private String buildKey(String ip, String username) {
        String normIp = ip == null ? "unknown" : ip.trim();
        String normUser = username == null ? "" : username.trim().toLowerCase();
        return normIp + "|" + normUser;
    }

    private record AttemptRecord(int failedCount, Instant lockedUntil) {
    }
}
