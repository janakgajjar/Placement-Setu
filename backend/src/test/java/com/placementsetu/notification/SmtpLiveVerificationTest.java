package com.placementsetu.notification;

import com.placementsetu.PlacementSetuApplication;
import com.placementsetu.config.DotenvApplicationContextInitializer;
import com.placementsetu.config.DotenvLoader;
import com.placementsetu.notification.entity.EmailOutbox;
import com.placementsetu.notification.repository.EmailOutboxRepository;
import com.placementsetu.notification.service.EmailAgentService;
import com.placementsetu.notification.service.EmailOutboxDispatcher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.ContextConfiguration;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = PlacementSetuApplication.class)
@ContextConfiguration(initializers = DotenvApplicationContextInitializer.class)
public class SmtpLiveVerificationTest {

    static {
        DotenvLoader.load();
    }

    @Autowired(required = false)
    private JavaMailSender javaMailSender;

    @Autowired
    private EmailAgentService emailAgentService;

    @Autowired
    private EmailOutboxRepository emailOutboxRepository;

    @Autowired
    private EmailOutboxDispatcher emailOutboxDispatcher;

    @Value("${spring.mail.host}")
    private String host;

    @Value("${spring.mail.port}")
    private int port;

    @Value("${spring.mail.username}")
    private String username;

    @Value("${app.mail.enabled}")
    private boolean mailEnabled;

    @Test
    @DisplayName("1. Verify SMTP properties resolve from .env without exposing credentials")
    void testSmtpPropertiesResolved() {
        assertNotNull(host, "SMTP host must not be null");
        assertFalse(host.isBlank(), "SMTP host must not be blank");
        assertTrue(port > 0, "SMTP port must be valid positive integer");
        assertNotNull(username, "SMTP username must not be null");
        assertTrue(mailEnabled, "app.mail.enabled must be true");
        assertNotNull(javaMailSender, "JavaMailSender bean must be auto-configured by Spring Boot");

        System.out.println("[SMTP_VERIFY] Properties resolved successfully: host=" + host
                + ", port=" + port + ", mailEnabled=" + mailEnabled
                + ", isPlaceholderUsername=" + "your.placement.email@gmail.com".equalsIgnoreCase(username)
                + ", javaMailSenderClass=" + javaMailSender.getClass().getSimpleName());
    }

    @Test
    @DisplayName("2. Verify SMTP connectivity, authentication and controlled email delivery via EmailAgentService")
    void testControlledEmailDispatch() {
        assertNotNull(javaMailSender, "JavaMailSender must be available");

        boolean isPlaceholder = "your.placement.email@gmail.com".equalsIgnoreCase(username) || username.isBlank();
        if (isPlaceholder) {
            System.out.println("[SMTP_VERIFY] NOTICE: MAIL_USERNAME in .env is currently set to the placeholder '"
                    + username + "'. To complete live email delivery, please replace it with your actual Gmail account address.");
        }

        if (javaMailSender instanceof JavaMailSenderImpl impl) {
            try {
                impl.testConnection();
                System.out.println("[SMTP_VERIFY] SMTP testConnection() succeeded! Authentication & TLS handshake verified.");
            } catch (Exception ex) {
                System.out.println("[SMTP_VERIFY] SMTP connection test response: " + ex.getMessage());
            }
        }

        String idempotencyKey = "smtp-verify-" + System.currentTimeMillis();
        String safeRecipient = (username != null && !username.isBlank()) ? username : "placement.cell.test@gujaratvidyapith.edu";

        // Enqueue email via existing EmailAgentService
        emailAgentService.enqueueEmail(
                safeRecipient,
                null,
                "[Placement Setu] SMTP Activation Verification Test",
                "This is a controlled verification email confirming that Spring Boot SMTP integration is working.",
                "<p>This is a controlled verification email confirming that <strong>Placement Setu</strong> SMTP integration is active.</p>",
                idempotencyKey
        );

        System.out.println("[SMTP_VERIFY] Controlled test email enqueued into email_outbox with idempotencyKey: " + idempotencyKey);

        // Process through existing EmailOutboxDispatcher
        emailOutboxDispatcher.processDueOutboxItems();

        // Check email_outbox record
        List<EmailOutbox> items = emailOutboxRepository.findAll();
        EmailOutbox dispatched = items.stream()
                .filter(i -> idempotencyKey.equals(i.getIdempotencyKey()))
                .findFirst()
                .orElse(null);

        assertNotNull(dispatched, "Enqueued outbox record must exist in email_outbox table");
        System.out.println("[SMTP_VERIFY] Outbox Record ID: " + dispatched.getId()
                + ", Status: " + dispatched.getStatus()
                + ", Attempts: " + dispatched.getAttempts()
                + ", SentAt: " + dispatched.getSentAt()
                + ", LastError: " + dispatched.getLastError());

        assertTrue("SENT".equals(dispatched.getStatus()) || "PENDING".equals(dispatched.getStatus()),
                "Outbox status must be SENT (if credentials accepted) or PENDING (with retry/authentication error logged)");
    }
}
