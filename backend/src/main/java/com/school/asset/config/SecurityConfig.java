// backend/src/main/java/com/school/asset/config/SecurityConfig.java
package com.school.asset.config;

import com.school.asset.security.CustomAuthenticationFailureHandler;
import com.school.asset.security.CustomAuthenticationSuccessHandler;
import com.school.asset.security.CustomUserDetailsService;
import com.school.asset.security.LoginRateLimitFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.RegexRequestMatcher;

/**
 * Spring Security configuration: form login, BCrypt passwords, CSRF protection,
 * session cookie hygiene, login rate-limiting filter, and role-based URL +
 * method access control.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

        private final CustomUserDetailsService userDetailsService;
        private final LoginRateLimitFilter loginRateLimitFilter;
        private final CustomAuthenticationSuccessHandler successHandler;
        private final CustomAuthenticationFailureHandler failureHandler;

        @Bean
        public PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder(10);
        }

        @Bean
        public DaoAuthenticationProvider authenticationProvider() {
                DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
                provider.setUserDetailsService(userDetailsService);
                provider.setPasswordEncoder(passwordEncoder());
                return provider;
        }

        @Bean
        public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
                return config.getAuthenticationManager();
        }

        @Bean
        public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
                http
                                .authenticationProvider(authenticationProvider())
                                .addFilterBefore(loginRateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                                .authorizeHttpRequests(auth -> auth
                                                // Public resources and health endpoint
                                                .requestMatchers("/login", "/register", "/register/**", "/css/**", "/js/**", "/img/**", "/images/**",
                                                                "/favicon.ico",
                                                                "/error", "/error/**", "/actuator/health")
                                                .permitAll()

                                                // ADMIN only
                                                .requestMatchers("/admin/**").hasRole("ADMIN")
                                                .requestMatchers(HttpMethod.POST, "/procurement/*/approve",
                                                                "/procurement/*/reject")
                                                .hasRole("ADMIN")

                                                // Asset detail & health history chart are accessible to all
                                                // authenticated users
                                                .requestMatchers(RegexRequestMatcher
                                                                .regexMatcher(HttpMethod.GET, "^/assets/\\d+$"))
                                                .authenticated()
                                                .requestMatchers(RegexRequestMatcher.regexMatcher(HttpMethod.GET,
                                                                "^/assets/\\d+/health-history$"))
                                                .authenticated()

                                                // Asset management, locations & QR printing/generation: MANAGER or ADMIN
                                                .requestMatchers("/assets", "/assets/**", "/locations", "/locations/**")
                                                .hasAnyRole("MANAGER", "ADMIN")

                                                // Teacher / authenticated loan endpoints
                                                .requestMatchers("/my-loans", "/my-loans/**").authenticated()
                                                .requestMatchers(RegexRequestMatcher.regexMatcher(HttpMethod.POST,
                                                                "^/loans/\\d+/extend-request$"))
                                                .authenticated()
                                                .requestMatchers(RegexRequestMatcher.regexMatcher(HttpMethod.GET,
                                                                "^/loans/\\d+/(slip|return-report)\\.pdf$"))
                                                .authenticated()

                                                // Loan issuance, return, overdue, extensions approval: MANAGER or ADMIN
                                                .requestMatchers("/loans", "/loans/**", "/extensions", "/extensions/**")
                                                .hasAnyRole("MANAGER", "ADMIN")

                                                // Maintenance, inventory, reports, AI recommendations, procurement:
                                                // MANAGER or ADMIN
                                                .requestMatchers("/maintenance", "/maintenance/**",
                                                                "/inventory", "/inventory/**",
                                                                "/reports", "/reports/**",
                                                                "/recommendations", "/recommendations/**",
                                                                "/procurement", "/procurement/**")
                                                .hasAnyRole("MANAGER", "ADMIN")

                                                // Internal JSON APIs
                                                .requestMatchers("/api/users/search", "/api/dashboard/**",
                                                                "/api/ai/classify-image")
                                                .hasAnyRole("MANAGER", "ADMIN")
                                                .requestMatchers("/api/notifications/**").authenticated()

                                                // General authenticated pages
                                                .requestMatchers("/", "/dashboard", "/scan", "/scan/**",
                                                                "/damage-reports", "/damage-reports/**",
                                                                "/notifications", "/notifications/**",
                                                                "/profile", "/profile/**", "/uploads/**")
                                                .authenticated()

                                                .anyRequest().authenticated())
                                .formLogin(form -> form
                                                .loginPage("/login")
                                                .loginProcessingUrl("/login")
                                                .usernameParameter("username")
                                                .passwordParameter("password")
                                                .successHandler(successHandler)
                                                .failureHandler(failureHandler)
                                                .permitAll())
                                .logout(logout -> logout
                                                .logoutUrl("/logout")
                                                .logoutSuccessUrl("/login?logout=true")
                                                .invalidateHttpSession(true)
                                                .clearAuthentication(true)
                                                .deleteCookies("SAM_SESSION")
                                                .permitAll())
                                .sessionManagement(session -> session
                                                .sessionFixation(sf -> sf.migrateSession())
                                                .invalidSessionUrl("/login?expired=true"))
                                .exceptionHandling(ex -> ex
                                                .accessDeniedPage("/error/403"))
                                .headers(headers -> headers
                                                .frameOptions(frame -> frame.sameOrigin()));

                return http.build();
        }
}
