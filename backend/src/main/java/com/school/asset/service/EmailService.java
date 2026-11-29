// backend/src/main/java/com/school/asset/service/EmailService.java
package com.school.asset.service;

import com.school.asset.config.AppProperties;
import com.school.asset.entity.Loan;
import com.school.asset.entity.User;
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

    public String buildEmailVerificationOtpBody(User user, String otpCode, int expireMinutes) {
        String baseUrl = normalizedBaseUrl();
        String verifyUrl = baseUrl + "/register/verify?email="
                + java.net.URLEncoder.encode(user.getEmail(), StandardCharsets.UTF_8);
        return """
                <div style="font-family: Arial, sans-serif; color: #1e293b; max-width: 600px;">
                    <h2 style="color: #1d4ed8; margin-bottom: 8px;">Xác nhận email đăng ký tài khoản</h2>
                    <p>Kính gửi thầy/cô <strong>%s</strong>,</p>
                    <p>Thầy/cô vừa đăng ký tài khoản trên hệ thống <strong>School Asset Manager — %s</strong>. Vui lòng nhập mã xác nhận 6 chữ số bên dưới để xác thực địa chỉ email:</p>
                    <div style="margin: 20px 0; padding: 18px; background: #eff6ff; border: 2px dashed #3b82f6; border-radius: 10px; text-align: center;">
                        <div style="font-size: 12px; text-transform: uppercase; letter-spacing: 1px; color: #1d4ed8; margin-bottom: 6px;">Mã xác nhận email</div>
                        <div style="font-size: 32px; font-weight: 700; letter-spacing: 8px; color: #0f172a; font-family: 'Courier New', monospace;">%s</div>
                        <div style="font-size: 12px; color: #64748b; margin-top: 8px;">Mã có hiệu lực trong vòng <strong>%d phút</strong>.</div>
                    </div>
                    <p>Sau khi xác nhận email thành công, hồ sơ của thầy/cô sẽ được chuyển tới <strong>Ban Giám hiệu nhà trường</strong> phê duyệt. Khi được duyệt, hệ thống sẽ gửi email thông báo để thầy/cô đăng nhập.</p>
                    <p><a href="%s" style="display: inline-block; padding: 10px 18px; background: #2563eb; color: #ffffff; text-decoration: none; border-radius: 6px;">Mở trang nhập mã xác nhận</a></p>
                    <p style="font-size: 12px; color: #64748b;">Nếu thầy/cô không thực hiện đăng ký này, vui lòng bỏ qua email này.<br>%s &middot; Hệ thống Quản lý Cơ sở vật chất</p>
                </div>
                """.formatted(
                escapeHtml(user.getFullName()),
                escapeHtml(appProperties.getSchoolName()),
                escapeHtml(otpCode),
                expireMinutes,
                verifyUrl,
                escapeHtml(appProperties.getSchoolName())
        );
    }

    public String buildPendingApprovalAdminNoticeBody(User teacher) {
        String baseUrl = normalizedBaseUrl();
        return """
                <div style="font-family: Arial, sans-serif; color: #1e293b; max-width: 600px;">
                    <h2 style="color: #d97706; margin-bottom: 8px;">Có tài khoản giáo viên mới chờ phê duyệt</h2>
                    <p>Kính gửi <strong>Ban Giám hiệu %s</strong>,</p>
                    <p>Một tài khoản giáo viên vừa hoàn tất xác nhận email và đang chờ phê duyệt để truy cập hệ thống:</p>
                    <table style="border-collapse: collapse; width: 100%%; margin: 12px 0;">
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #f8fafc; width: 35%%;"><strong>Họ và tên</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;">%s</td>
                        </tr>
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #f8fafc;"><strong>Email</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;">%s</td>
                        </tr>
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #f8fafc;"><strong>Điểm trường</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;">%s</td>
                        </tr>
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #f8fafc;"><strong>Môn giảng dạy</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;">%s</td>
                        </tr>
                    </table>
                    <p><a href="%s/admin/users?approvalStatus=PENDING_APPROVAL" style="display: inline-block; padding: 10px 18px; background: #2563eb; color: #ffffff; text-decoration: none; border-radius: 6px;">Xem &amp; Phê duyệt tài khoản</a></p>
                    <p style="font-size: 12px; color: #64748b;">%s &middot; Hệ thống Quản lý Cơ sở vật chất</p>
                </div>
                """.formatted(
                escapeHtml(appProperties.getSchoolName()),
                escapeHtml(teacher.getFullName()),
                escapeHtml(teacher.getEmail()),
                escapeHtml(teacher.getCampus() != null ? teacher.getCampus() : "-"),
                escapeHtml(teacher.getTeachingSubject() != null ? teacher.getTeachingSubject() : "-"),
                baseUrl,
                escapeHtml(appProperties.getSchoolName())
        );
    }

    public String buildAccountApprovedEmailBody(User user) {
        String baseUrl = normalizedBaseUrl();
        return """
                <div style="font-family: Arial, sans-serif; color: #1e293b; max-width: 600px;">
                    <h2 style="color: #16a34a; margin-bottom: 8px;">Tài khoản của bạn đã được phê duyệt!</h2>
                    <p>Kính gửi thầy/cô <strong>%s</strong>,</p>
                    <p><strong>Ban Giám hiệu %s</strong> đã phê duyệt và kích hoạt tài khoản của thầy/cô trên hệ thống <strong>School Asset Manager</strong>.</p>
                    <table style="border-collapse: collapse; width: 100%%; margin: 12px 0;">
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #f0fdf4; width: 38%%;"><strong>Email đăng nhập</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;"><strong>%s</strong></td>
                        </tr>
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #f0fdf4;"><strong>Tên tài khoản</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;"><code>%s</code></td>
                        </tr>
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #f0fdf4;"><strong>Điểm trường</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;">%s</td>
                        </tr>
                        <tr>
                            <td style="padding: 8px; border: 1px solid #cbd5e1; background: #f0fdf4;"><strong>Môn giảng dạy</strong></td>
                            <td style="padding: 8px; border: 1px solid #cbd5e1;">%s</td>
                        </tr>
                    </table>
                    <p>Ngay bây giờ thầy/cô có thể đăng nhập bằng <strong>địa chỉ email</strong> (hoặc tên tài khoản) cùng mật khẩu đã đăng ký để sử dụng đầy đủ các tính năng của hệ thống.</p>
                    <p><a href="%s/login" style="display: inline-block; padding: 11px 20px; background: #16a34a; color: #ffffff; font-weight: 600; text-decoration: none; border-radius: 6px;">Đăng nhập hệ thống ngay</a></p>
                    <p style="font-size: 12px; color: #64748b;">%s &middot; Hệ thống Quản lý Cơ sở vật chất</p>
                </div>
                """.formatted(
                escapeHtml(user.getFullName()),
                escapeHtml(appProperties.getSchoolName()),
                escapeHtml(user.getEmail()),
                escapeHtml(user.getUsername()),
                escapeHtml(user.getCampus() != null ? user.getCampus() : "Điểm trường chính"),
                escapeHtml(user.getTeachingSubject() != null ? user.getTeachingSubject() : "-"),
                baseUrl,
                escapeHtml(appProperties.getSchoolName())
        );
    }

    public String buildAccountRejectedEmailBody(User user) {
        return """
                <div style="font-family: Arial, sans-serif; color: #1e293b; max-width: 600px;">
                    <h2 style="color: #dc2626; margin-bottom: 8px;">Thông báo về yêu cầu đăng ký tài khoản</h2>
                    <p>Kính gửi thầy/cô <strong>%s</strong>,</p>
                    <p>Yêu cầu đăng ký tài khoản với email <strong>%s</strong> trên hệ thống quản lý cơ sở vật chất của <strong>%s</strong> hiện chưa được Ban Giám hiệu phê duyệt.</p>
                    <p>Vui lòng kiểm tra lại thông tin công tác hoặc liên hệ trực tiếp Ban Giám hiệu / Tổ Thiết bị nhà trường để được hỗ trợ kích hoạt tài khoản.</p>
                    <p style="font-size: 12px; color: #64748b;">%s &middot; Hệ thống Quản lý Cơ sở vật chất</p>
                </div>
                """.formatted(
                escapeHtml(user.getFullName()),
                escapeHtml(user.getEmail()),
                escapeHtml(appProperties.getSchoolName()),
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
