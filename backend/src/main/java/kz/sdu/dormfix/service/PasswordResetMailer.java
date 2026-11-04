package kz.sdu.dormfix.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

/**
 * Sends the password reset link by e-mail.
 * <p>
 * E-mail is switched on by setting {@code SPRING_MAIL_HOST} (plus username/password, see the README).
 * Without it nothing can be sent, so the link is written to the server log instead: handy for local
 * development. Once real mail is configured the token is NOT written to the log.
 */
@Component
public class PasswordResetMailer {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailer.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String frontendUrl;
    private final String from;

    public PasswordResetMailer(ObjectProvider<JavaMailSender> mailSender,
                               @Value("${app.frontend-url}") String frontendUrl,
                               @Value("${app.mail-from}") String from) {
        this.mailSender = mailSender;
        this.frontendUrl = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
        this.from = from;

        JavaMailSender sender = configuredSender();
        if (sender instanceof JavaMailSenderImpl impl) {
            log.info("Password reset e-mails are ON: SMTP {}:{} as {}, from {}",
                    impl.getHost(), impl.getPort(), impl.getUsername() == null ? "(no login)" : impl.getUsername(), from);
        } else {
            log.info("Password reset e-mails are OFF (no SMTP configured): reset links are printed in this log. "
                    + "Copy .env.example to .env to turn them on.");
        }
    }

    /** The mail sender, or null when SMTP is not configured (an empty SPRING_MAIL_HOST counts as not configured). */
    private JavaMailSender configuredSender() {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender instanceof JavaMailSenderImpl impl && (impl.getHost() == null || impl.getHost().isBlank())) {
            return null;
        }
        return sender;
    }

    public void sendResetLink(String email, String token, int validMinutes) {
        String link = frontendUrl + "/reset-password#token=" + token;
        JavaMailSender sender = configuredSender();
        if (sender == null) {
            log.info("E-mail is not configured. Password reset link for {}: {}", email, link);
            return;
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(from);
            msg.setTo(email);
            msg.setSubject("SDU DormFix: reset your password");
            msg.setText("Hello,\n\nSomeone asked to reset the password of your SDU DormFix account.\n"
                    + "Open this link to choose a new one (valid for " + validMinutes + " minutes):\n\n"
                    + link + "\n\nIf this was not you, just ignore this e-mail.\n");
            sender.send(msg);
        } catch (Exception e) {
            // Never tell the caller whether the address exists or whether mail worked.
            log.error("Could not send the password reset e-mail to {}: {}", email, e.getMessage());
        }
    }
}
