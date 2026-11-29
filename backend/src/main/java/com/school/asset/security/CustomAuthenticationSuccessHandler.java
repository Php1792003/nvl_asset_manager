// backend/src/main/java/com/school/asset/security/CustomAuthenticationSuccessHandler.java
package com.school.asset.security;

import com.school.asset.repository.UserRepository;
import com.school.asset.util.AppConstants;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Resets login rate limits, records {@code last_login_at}, and redirects to the originally requested URL
 * (such as {@code /scan/{qrToken}}) or to {@code /dashboard} by default.
 */
@Component
public class CustomAuthenticationSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

    private final LoginRateLimitService loginRateLimitService;
    private final UserRepository userRepository;

    public CustomAuthenticationSuccessHandler(LoginRateLimitService loginRateLimitService,
                                              UserRepository userRepository) {
        this.loginRateLimitService = loginRateLimitService;
        this.userRepository = userRepository;
        setDefaultTargetUrl("/dashboard");
        setAlwaysUseDefaultTargetUrl(false);
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws ServletException, IOException {
        String ip = SecurityUtils.resolveClientIp(request);
        String username = authentication.getName();
        loginRateLimitService.recordSuccess(ip, username);
        String submitted = request.getParameter("username");
        if (submitted != null && !submitted.isBlank() && !submitted.equalsIgnoreCase(username)) {
            loginRateLimitService.recordSuccess(ip, submitted);
        }

        if (authentication.getPrincipal() instanceof CustomUserDetails details) {
            userRepository.findById(details.getId()).ifPresent(user -> {
                user.setLastLoginAt(AppConstants.now());
                userRepository.save(user);
            });
        }

        super.onAuthenticationSuccess(request, response, authentication);
    }
}
