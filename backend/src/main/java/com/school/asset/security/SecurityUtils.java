// backend/src/main/java/com/school/asset/security/SecurityUtils.java
package com.school.asset.security;

import com.school.asset.entity.enums.Role;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;

/**
 * Convenience helpers for accessing the current authenticated principal and client IP.
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static Optional<CustomUserDetails> getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return Optional.empty();
        }
        Object principal = auth.getPrincipal();
        if (principal instanceof CustomUserDetails userDetails) {
            return Optional.of(userDetails);
        }
        return Optional.empty();
    }

    public static CustomUserDetails requireCurrentUser() {
        return getCurrentUser()
                .orElseThrow(() -> new IllegalStateException("Phiên đăng nhập không hợp lệ hoặc đã hết hạn."));
    }

    public static Long getCurrentUserId() {
        return getCurrentUser().map(CustomUserDetails::getId).orElse(null);
    }

    public static String getCurrentUsername() {
        return getCurrentUser().map(CustomUserDetails::getUsername).orElse("system");
    }

    public static boolean hasRole(Role role) {
        return getCurrentUser().map(u -> u.getRole() == role).orElse(false);
    }

    public static boolean isManagerOrAdmin() {
        return getCurrentUser().map(CustomUserDetails::isManagerOrAdmin).orElse(false);
    }

    public static String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(realIp)) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    public static String getCurrentClientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return resolveClientIp(attrs.getRequest());
        }
        return null;
    }
}
