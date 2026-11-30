// backend/src/test/java/com/school/asset/service/BaseUrlResolutionTest.java
package com.school.asset.service;

import com.school.asset.config.AppProperties;
import com.school.asset.entity.Asset;
import com.school.asset.entity.Loan;
import com.school.asset.entity.User;
import com.school.asset.repository.NotificationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class BaseUrlResolutionTest {

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;
    @Mock
    private NotificationRepository notificationRepository;

    private AppProperties appProperties;
    private EmailService emailService;
    private QrService qrService;

    @BeforeEach
    void setUp() {
        appProperties = new AppProperties();
        emailService = new EmailService(mailSenderProvider, appProperties, notificationRepository);
        qrService = new QrService(appProperties);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void resolvedBaseUrl_defaultsToPrimaryDomainAndNeverLeaksLocalhost() {
        assertThat(appProperties.resolvedBaseUrl()).isEqualTo("https://thcsnguyenvanlinhcsvc.cloud");

        appProperties.setBaseUrl("   ");
        assertThat(appProperties.resolvedBaseUrl()).isEqualTo("https://thcsnguyenvanlinhcsvc.cloud");

        appProperties.setBaseUrl("http://localhost:8080");
        assertThat(appProperties.resolvedBaseUrl()).isEqualTo("https://thcsnguyenvanlinhcsvc.cloud");

        appProperties.setBaseUrl("http://127.0.0.1:8080/");
        assertThat(appProperties.resolvedBaseUrl()).isEqualTo("https://thcsnguyenvanlinhcsvc.cloud");

        appProperties.setBaseUrl("https://thcsnguyenvanlinhcsvc.cloud///");
        assertThat(appProperties.resolvedBaseUrl()).isEqualTo("https://thcsnguyenvanlinhcsvc.cloud");

        appProperties.setBaseUrl("https://csvc.truongkhac.edu.vn/");
        assertThat(appProperties.resolvedBaseUrl()).isEqualTo("https://csvc.truongkhac.edu.vn");
    }

    @Test
    void resolvedBaseUrl_usesActivePublicRequestOriginWhenConfiguredAsLocalhost() {
        appProperties.setBaseUrl("http://localhost:8080");
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setScheme("https");
        req.setServerName("thcsnguyenvanlinhcsvc.cloud");
        req.setServerPort(443);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));

        Asset asset = new Asset();
        asset.setQrToken("token-prod-1");
        assertThat(qrService.buildScanUrl(asset))
                .isEqualTo("https://thcsnguyenvanlinhcsvc.cloud/scan/token-prod-1");
    }

    @Test
    void emailButtons_allPointToPrimaryDomain_neverLocalhost() {
        User teacher = new User();
        teacher.setFullName("Nguyễn Văn A");
        teacher.setUsername("gv.a");
        teacher.setEmail("a@thcsnguyenvanlinhcsvc.cloud");
        teacher.setCampus("Điểm trường chính");
        teacher.setTeachingSubject("Tin học");

        Asset asset = new Asset();
        asset.setAssetCode("TB-2026-00001");
        asset.setName("Máy chiếu Epson");
        asset.setQrToken("token-abc-123");

        Loan loan = new Loan();
        loan.setBorrower(teacher);
        loan.setAsset(asset);
        loan.setDueDate(LocalDate.of(2026, 12, 1));

        String dueSoon = emailService.buildDueSoonEmailBody(loan);
        String overdue = emailService.buildOverdueEmailBody(loan, 3, false);
        String otp = emailService.buildEmailVerificationOtpBody(teacher, "123456", 15);
        String pendingAdmin = emailService.buildPendingApprovalAdminNoticeBody(teacher);
        String approved = emailService.buildAccountApprovedEmailBody(teacher);

        assertThat(dueSoon)
                .contains("href=\"https://thcsnguyenvanlinhcsvc.cloud/my-loans\"")
                .doesNotContain("localhost");
        assertThat(overdue)
                .contains("href=\"https://thcsnguyenvanlinhcsvc.cloud/my-loans\"")
                .doesNotContain("localhost");
        assertThat(otp)
                .contains("href=\"https://thcsnguyenvanlinhcsvc.cloud/register/verify?email=")
                .doesNotContain("localhost");
        assertThat(pendingAdmin)
                .contains("href=\"https://thcsnguyenvanlinhcsvc.cloud/admin/users?approvalStatus=PENDING_APPROVAL\"")
                .doesNotContain("localhost");
        assertThat(approved)
                .contains("href=\"https://thcsnguyenvanlinhcsvc.cloud/login\"")
                .doesNotContain("localhost");
    }

    @Test
    void qrScanUrl_pointsToPrimaryDomain_neverLocalhost() {
        Asset asset = new Asset();
        asset.setQrToken("qr-uuid-999");

        String scanUrl = qrService.buildScanUrl(asset);
        assertThat(scanUrl)
                .isEqualTo("https://thcsnguyenvanlinhcsvc.cloud/scan/qr-uuid-999")
                .doesNotContain("localhost");
    }
}
