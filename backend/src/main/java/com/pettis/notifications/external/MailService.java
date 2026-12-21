// The one door for outgoing email, with the mail server from the settings.
// Feature: Notifications.
package com.pettis.notifications.external;

import com.pettis.common.config.AppProperties;
import com.pettis.common.config.AsyncConfig;
import com.pettis.common.config.PublicLinks;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * The one door for outgoing email. Sends HTML plus plain text through SMTP (spring.mail.*). When no SMTP server is set
 * it uses the EMAIL_* provider (Brevo, Resend or SendGrid) instead, and when neither is set it only writes a log line.
 * Nothing here ever throws to the caller: a mail problem must not break the action that caused it.
 * The recipient is always the address saved on the user's account.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final ObjectProvider<JavaMailSender> smtp;
    private final EmailService provider;
    private final AppProperties props;
    private final String host;
    private final String from;
    private final String fromName;

    public MailService(ObjectProvider<JavaMailSender> smtp, EmailService provider, AppProperties props,
                       @Value("${spring.mail.host:}") String host, @Value("${app.mail.from:}") String from,
                       @Value("${app.mail.from-name:Pettis}") String fromName) {
        this.smtp = smtp;
        this.provider = provider;
        this.props = props;
        this.host = host == null ? "" : host.trim();
        this.from = from == null ? "" : from.trim();
        this.fromName = fromName == null || fromName.isBlank() ? "Pettis" : fromName.trim();
        if (smtpReady()) {
            log.info("Email: sending through SMTP");
        } else if (provider.isConfigured()) {
            log.info("Email: sending through {}", provider.provider());
        } else {
            log.warn("Email is off: set MAIL_HOST, MAIL_USERNAME, MAIL_PASSWORD and MAIL_FROM (or EMAIL_API_KEY and "
                    + "EMAIL_SENDER_EMAIL). The app works without it.");
        }
    }

    public boolean smtpReady() {
        return !host.isEmpty() && !from.isEmpty() && smtp.getIfAvailable() != null;
    }

    public boolean isConfigured() {
        return smtpReady() || provider.isConfigured();
    }

    /** One notification email in the background. path is a page of the app ("/bookings") or a full address. */
    @Async(AsyncConfig.NOTIFY)
    public void sendNotification(String toEmail, String toName, String title, String body, String path) {
        String firstName = firstName(toName);
        String url = PublicLinks.page(props, path);
        String settings = PublicLinks.page(props, "/settings");
        sendNow(toEmail, toName, title, MailTemplates.html(firstName, title, body, "Open in Pettis", url, settings),
                MailTemplates.text(firstName, title, body, url, settings));
    }

    /** Sends and waits for the result. text may be null for an HTML-only email. */
    public EmailService.SendResult sendNow(String toEmail, String toName, String subject, String html, String text) {
        if (toEmail == null || toEmail.isBlank()) {
            return EmailService.SendResult.failed("No recipient email address.");
        }
        if (isDemoAddress(toEmail)) {
            log.debug("Email skipped, this is a demo account: \"{}\"", subject);
            return EmailService.SendResult.failed("This is a demo account, so no email was sent.");
        }
        if (!smtpReady()) {
            return provider.send(toEmail, toName, subject, html); // logs and explains when it is not set up either
        }
        // ===== IMPORTANT: external call to the mail server, every failure is caught and logged =====
        try {
            JavaMailSender sender = smtp.getObject();
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(new InternetAddress(from, fromName, StandardCharsets.UTF_8.name()));
            helper.setTo(toEmail);
            helper.setSubject(subject);
            if (text == null) {
                helper.setText(html, true);
            } else {
                helper.setText(text, html);
            }
            sender.send(message);
            return EmailService.SendResult.ok("Email sent to " + toEmail + ".");
        } catch (Exception e) {
            log.warn("Email \"{}\" could not be sent: {}", subject, e.getClass().getSimpleName());
            return EmailService.SendResult.failed("The mail server did not accept the email. Check the MAIL_* settings.");
        }
    }

    /** Reserved domains such as pettis.example never receive mail, so nothing is sent to demo accounts. */
    static boolean isDemoAddress(String email) {
        String e = email.trim().toLowerCase(Locale.ROOT);
        return e.endsWith(".example") || e.endsWith(".test") || e.endsWith(".invalid") || e.endsWith("@example.com");
    }

    private static String firstName(String fullName) {
        return fullName == null || fullName.isBlank() ? "there" : fullName.trim().split("\\s+")[0];
    }
}
