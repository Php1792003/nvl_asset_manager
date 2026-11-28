// backend/src/main/java/com/school/asset/security/LoginRateLimitFilter.java
package com.school.asset.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Rejects POST /login requests when the (IP, username) pair is temporarily locked due to failed attempts.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private final LoginRateLimitService loginRateLimitService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if ("POST".equalsIgnoreCase(request.getMethod()) && "/login".equals(request.getServletPath())) {
            String ip = SecurityUtils.resolveClientIp(request);
            String username = request.getParameter("username");
            long remainingMinutes = loginRateLimitService.remainingLockMinutes(ip, username);
            if (remainingMinutes > 0) {
                log.warn("Blocked rate-limited login for username='{}' from IP={}", username, ip);
                response.sendRedirect(request.getContextPath() + "/login?locked=true&minutes=" + remainingMinutes);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }
}
