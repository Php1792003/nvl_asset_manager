// backend/src/main/java/com/school/asset/security/CustomAuthenticationFailureHandler.java
package com.school.asset.security;

import com.school.asset.entity.User;
import com.school.asset.entity.enums.ApprovalStatus;
import com.school.asset.repository.UserRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Records failed login attempts for rate limiting and redirects back to /login with a clear status parameter.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CustomAuthenticationFailureHandler implements AuthenticationFailureHandler {

    private final LoginRateLimitService loginRateLimitService;
    private final UserRepository userRepository;

    @Override
    public void onAuthenticationFailure(HttpServletRequest request,
                                        HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {
        String ip = SecurityUtils.resolveClientIp(request);
        String username = request.getParameter("username");
        String ctx = request.getContextPath();

        if (exception instanceof DisabledException) {
            log.info("Inactive/unapproved user login attempt: identifier='{}', IP={}", username, ip);
            Optional<User> matched = resolveUser(username);
            if (matched.isPresent()) {
                User user = matched.get();
                if (!user.isEmailVerified() || user.getApprovalStatus() == ApprovalStatus.PENDING_EMAIL) {
                    String encodedEmail = user.getEmail() != null
                            ? URLEncoder.encode(user.getEmail(), StandardCharsets.UTF_8)
                            : "";
                    response.sendRedirect(ctx + "/login?unverified=true&email=" + encodedEmail);
                    return;
                }
                if (user.getApprovalStatus() == ApprovalStatus.PENDING_APPROVAL) {
                    response.sendRedirect(ctx + "/login?pendingApproval=true");
                    return;
                }
                if (user.getApprovalStatus() == ApprovalStatus.REJECTED) {
                    response.sendRedirect(ctx + "/login?rejected=true");
                    return;
                }
            }
            response.sendRedirect(ctx + "/login?disabled=true");
            return;
        }

        log.warn("Login failed for username='{}' from IP={}: {} - {}",
                username, ip, exception.getClass().getSimpleName(), exception.getMessage());

        loginRateLimitService.recordFailure(ip, username);
        long remainingMinutes = loginRateLimitService.remainingLockMinutes(ip, username);
        if (remainingMinutes > 0) {
            log.warn("Account login rate limit triggered: username='{}', IP={}, lock={}m", username, ip, remainingMinutes);
            response.sendRedirect(ctx + "/login?locked=true&minutes=" + remainingMinutes);
            return;
        }

        response.sendRedirect(ctx + "/login?error=true");
    }

    private Optional<User> resolveUser(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return Optional.empty();
        }
        String key = identifier.trim();
        return userRepository.findByUsernameIgnoreCase(key)
                .or(() -> userRepository.findByEmailIgnoreCase(key));
    }
}
