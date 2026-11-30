// backend/src/main/java/com/school/asset/config/AppProperties.java
package com.school.asset.config;

import jakarta.servlet.http.HttpServletRequest;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * Strongly typed binding for custom {@code app.*} properties in application.yml.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    public static final String DEFAULT_BASE_URL = "https://thcsnguyenvanlinhcsvc.cloud";

    private String baseUrl = DEFAULT_BASE_URL;
    private String schoolName = "Trường THCS Nguyễn Văn Linh";
    private String timezone = "Asia/Ho_Chi_Minh";
    private String dateFormat = "dd/MM/yyyy";
    private String datetimeFormat = "dd/MM/yyyy HH:mm";

    /**
     * Returns normalized public base URL without trailing slash.
     * Never returns localhost/loopback URLs for QR codes or email links: if APP_BASE_URL is blank
     * or accidentally left as localhost, resolves the active public HTTP request origin or falls back
     * to {@link #DEFAULT_BASE_URL}.
     */
    public String resolvedBaseUrl() {
        String configured = normalizeUrl(baseUrl);
        if (configured == null || isLoopbackUrl(configured)) {
            String publicRequestOrigin = resolveCurrentPublicRequestOrigin();
            if (publicRequestOrigin != null) {
                return publicRequestOrigin;
            }
            return DEFAULT_BASE_URL;
        }
        return configured;
    }

    private static String normalizeUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isLoopbackUrl(String url) {
        try {
            String host = URI.create(url).getHost();
            if (host == null || host.isBlank()) {
                return false;
            }
            String lower = host.toLowerCase(Locale.ROOT);
            return "localhost".equals(lower)
                    || "127.0.0.1".equals(lower)
                    || "0.0.0.0".equals(lower)
                    || "::1".equals(lower)
                    || "[::1]".equals(lower);
        } catch (Exception ex) {
            return false;
        }
    }

    private static String resolveCurrentPublicRequestOrigin() {
        try {
            RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
            if (!(attrs instanceof ServletRequestAttributes servletAttrs)) {
                return null;
            }
            HttpServletRequest request = servletAttrs.getRequest();
            if (request == null) {
                return null;
            }
            String origin = normalizeUrl(ServletUriComponentsBuilder.fromContextPath(request).build().toUriString());
            if (origin != null && !isLoopbackUrl(origin)) {
                return origin;
            }
        } catch (Exception ignored) {
            // Outside an active HTTP servlet request (e.g. scheduled job or unit test).
        }
        return null;
    }

    private Upload upload = new Upload();
    private AssetConfig asset = new AssetConfig();
    private Qr qr = new Qr();
    private LoanConfig loan = new LoanConfig();
    private Reminder reminder = new Reminder();
    private Health health = new Health();
    private Mail mail = new Mail();
    private Security security = new Security();

    @Getter
    @Setter
    public static class Upload {
        private String dir = "./uploads";
        private long maxSizeBytes = 5_242_880L;
        private List<String> allowedContentTypes = List.of("image/jpeg", "image/png", "image/webp");
        private List<String> allowedExtensions = List.of("jpg", "jpeg", "png", "webp");
    }

    @Getter
    @Setter
    public static class AssetConfig {
        private String codePrefix = "TB";
        private int pageSize = 20;
    }

    @Getter
    @Setter
    public static class Qr {
        private int defaultSize = 300;
        private int maxSize = 1000;
        private Label label = new Label();

        @Getter
        @Setter
        public static class Label {
            private int columns = 3;
            private int rows = 8;
            private float marginMm = 8f;
            private float gapMm = 2f;
        }
    }

    @Getter
    @Setter
    public static class LoanConfig {
        private int maxLoanDays = 90;
        private boolean blockIfOverdue = true;
        private int maxExtensions = 2;
        private int maxExtensionDays = 7;
    }

    @Getter
    @Setter
    public static class Reminder {
        private boolean enabled = true;
        private String cron = "0 0 7 * * *";
        private int dueSoonDaysBefore = 1;
        private int repeatEveryDays = 3;
        private int adminEscalationDays = 7;
    }

    @Getter
    @Setter
    public static class Health {
        private String cron = "0 30 1 * * *";
        private boolean computeOnStartup = true;
    }

    @Getter
    @Setter
    public static class Mail {
        private boolean enabled = false;
        private String from = "no-reply@school.edu.vn";
        private String fromName = "Hệ thống quản lý thiết bị";
    }

    @Getter
    @Setter
    public static class Security {
        private Login login = new Login();

        @Getter
        @Setter
        public static class Login {
            private int maxAttempts = 5;
            private int lockMinutes = 15;
        }
    }
}
