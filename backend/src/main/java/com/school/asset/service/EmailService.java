// backend/src/main/java/com/school/asset/service/EmailService.java
package com.school.asset.service;

import com.school.asset.config.AppProperties;
import com.school.asset.entity.Loan;
import com.school.asset.repository.NotificationRepository;
import com.school.asset.util.AppConstants;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

/**
 * Sends UTF-8 HTML reminder emails asynchronously.
 * Errors are caught and logged so email delivery problems never abort scheduled jobs or user requests.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final AppProperties appProperties;
    private final NotificationRepository notificationRepository;

    public boolean isMailEnabled() {
        return appProperties.getMail().isEnabled() && mailSenderProvider.getIfAvailable() != null;
    }

    /**
     * Dispatches an email asynchronously and marks {@code notification.sentEmail = true} on success.
     */
    @Async
    public void sendHtmlEmailAsync(String to,
                                   List<String> cc,
                                   String subject,
                                   String htmlBody,
                                   Long notificationId) {
        if (!StringUtils.hasText(to)) {
            log.debug("Skip email '{}': recipient address is empty", subject);
            return;
        }
        if (!appProperties.getMail().isEnabled()) {
            log.info("[MAIL DISABLED] Would send email to={} cc={} subject='{}'", to, cc, subject);
            return;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.warn("JavaMailSender bean not configured; skipping email to={}", to);
            return;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());

            String fromAddr = appProperties.getMail().getFrom();
            String fromName = appProperties.getMail().getFromName();
            if (StringUtils.hasText(fromName)) {
                helper.setFrom(fromAddr, fromName);
            } else {
                helper.setFrom(fromAddr);
            }

            helper.setTo(to.trim());

            List<String> validCc = cc == null ? Collections.emptyList()
                    : cc.stream()
                    .filter(StringUtils::hasText)
                    .map(String::trim)
                    .filter(addr -> !addr.equalsIgnoreCase(to.trim()))
                    .distinct()
                    .toList();
            if (!validCc.isEmpty()) {
                helper.setCc(validCc.toArray(new String[0]));
            }

            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            mailSender.send(message);

            log.info("Sent email '{}' to={} (cc={})", subject, to, validCc.size());

            if (notificationId != null) {
                notificationRepository.findById(notificationId).ifPresent(n -> {
                    n.setSentEmail(true);
                    notificationRepository.save(n);
                });
            }
        } catch (Exception ex) {
            log.error("Failed to send email '{}' to={}: {}", subject, to, ex.getMessage(), ex);
        }
    }

    public String buildDueSoonEmailBody(Loan loan) {
        String baseUrl = normalizedBaseUrl();
        return """
                <div style="font-family: Arial, sans-serif; color: #1e293b; max-width: 600px;">
                    <h2 style="color: #1d4ed8; margin-bottom: 8px;">%s</h2>
                    <p>Kính gửi <strong>%s</strong>,</p>
                    <p>Thiết bị sau đây bạn đang mượn <strong>sắp đến hạn trả vào ngày %s</strong>:</p>
                    <table style="border-collapse: collapse; width: 100%%; margin: 12px 0;">
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #f8fafc; width: 35%%;"><strong>Mã thiết bị</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;">%s</td>
                        </tr>
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #f8fafc;"><strong>Tên thiết bị</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;">%s</td>
                        </tr>
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #f8fafc;"><strong>Hạn trả</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;"><strong>%s</strong></td>
                        </tr>
                    </table>
                    <p>Vui lòng hoàn trả thiết bị đúng hạn cho Tổ Thiết bị hoặc gửi yêu cầu gia hạn trên hệ thống nếu cần tiếp tục sử dụng.</p>
                    <p><a href="%s/my-loans" style="display: inline-block; padding: 10px 16px; background: #2563eb; color: #ffffff; text-decoration: none; border-radius: 6px;">Xem thiết bị đang mượn</a></p>
                </div>
                """.formatted(
                escapeHtml(appProperties.getSchoolName()),
                escapeHtml(loan.getBorrower().getFullName()),
                loan.getDueDate().format(AppConstants.DATE_FORMATTER),
                escapeHtml(loan.getAsset().getAssetCode()),
                escapeHtml(loan.getAsset().getName()),
                loan.getDueDate().format(AppConstants.DATE_FORMATTER),
                baseUrl
        );
    }

    public String buildOverdueEmailBody(Loan loan, long overdueDays, boolean escalatedToAdmin) {
        String baseUrl = normalizedBaseUrl();
        String escalationNote = escalatedToAdmin
                ? "<p style=\"color: #b91c1c;\"><strong>Lưu ý:</strong> Thiết bị đã quá hạn từ 7 ngày trở lên nên thông báo này được gửi đồng thời tới Ban giám hiệu.</p>"
                : "";
        return """
                <div style="font-family: Arial, sans-serif; color: #1e293b; max-width: 600px;">
                    <h2 style="color: #dc2626; margin-bottom: 8px;">Cảnh báo thiết bị mượn quá hạn</h2>
                    <p>Kính gửi <strong>%s</strong>,</p>
                    <p>Thiết bị dưới đây hiện <strong style="color: #dc2626;">đã quá hạn trả %d ngày</strong> (hạn trả: %s):</p>
                    <table style="border-collapse: collapse; width: 100%%; margin: 12px 0;">
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #fef2f2; width: 35%%;"><strong>Mã thiết bị</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;">%s</td>
                        </tr>
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #fef2f2;"><strong>Tên thiết bị</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;">%s</td>
                        </tr>
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #fef2f2;"><strong>Hạn trả</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; color: #dc2626;"><strong>%s (quá hạn %d ngày)</strong></td>
                        </tr>
                    </table>
                    %s
                    <p>Đề nghị thầy/cô sớm bàn giao lại thiết bị cho Tổ Thiết bị để phục vụ kế hoạch giảng dạy chung.</p>
                    <p><a href="%s/my-loans" style="display: inline-block; padding: 10px 16px; background: #dc2626; color: #ffffff; text-decoration: none; border-radius: 6px;">Kiểm tra phiếu mượn</a></p>
                    <p style="font-size: 12px; color: #64748b;">%s &middot; Hệ thống Quản lý Cơ sở vật chất</p>
                </div>
                """.formatted(
                escapeHtml(loan.getBorrower().getFullName()),
                overdueDays,
                loan.getDueDate().format(AppConstants.DATE_FORMATTER),
                escapeHtml(loan.getAsset().getAssetCode()),
                escapeHtml(loan.getAsset().getName()),
                loan.getDueDate().format(AppConstants.DATE_FORMATTER),
                overdueDays,
                escalationNote,
                baseUrl,
                escapeHtml(appProperties.getSchoolName())
        );
    }

    private String normalizedBaseUrl() {
        String base = appProperties.getBaseUrl();
        if (!StringUtils.hasText(base)) {
            return "http://localhost:8080";
        }
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    private String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
