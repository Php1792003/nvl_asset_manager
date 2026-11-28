// backend/src/main/java/com/school/asset/config/AppProperties.java
package com.school.asset.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Strongly typed binding for custom {@code app.*} properties in application.yml.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String baseUrl = "http://localhost:8080";
    private String schoolName = "Trường THCS Nguyễn Văn Linh";
    private String timezone = "Asia/Ho_Chi_Minh";
    private String dateFormat = "dd/MM/yyyy";
    private String datetimeFormat = "dd/MM/yyyy HH:mm";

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
