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
 * Sends the one-time links of an account: "reset your password" and "confirm your e-mail".
 * <p>
 * E-mail is switched on by setting {@code SPRING_MAIL_HOST} (plus username/password, see the README).
 * Without it nothing can be sent, so the link is written to the server log instead: handy for local
 * development. Once real mail is configured the token is NOT written to the log.
 * <p>
 * Confirming the e-mail of new students ({@code app.email-verification}): {@code auto} (default) turns it on only
 * when mail can really be sent, so nobody is locked out on a server that cannot send mail; {@code true} always
 * requires it (links then go to the log when there is no SMTP); {@code false} never does.
 */
@Component
public class AccountMailer {

    private static final Logger log = LoggerFactory.getLogger(AccountMailer.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String frontendUrl;
    private final String from;
    private final String verificationMode;

    public AccountMailer(ObjectProvider<JavaMailSender> mailSender,
                         @Value("${app.frontend-url}") String frontendUrl,
                         @Value("${app.mail-from}") String from,
                         @Value("${app.email-verification:auto}") String verificationMode) {
        this.mailSender = mailSender;
        this.frontendUrl = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
        this.from = from;
        this.verificationMode = verificationMode.trim().toLowerCase();

        if (configuredSender() instanceof JavaMailSenderImpl impl) {
            log.info("E-mails are ON: SMTP {}:{} as {}, from {}",
                    impl.getHost(), impl.getPort(), impl.getUsername() == null ? "(no login)" : impl.getUsername(), from);
        } else {
            log.info("E-mails are OFF (no SMTP configured): password reset and confirmation links are printed in this log. "
                    + "Copy .env.example to .env to turn them on.");
        }
        log.info("E-mail confirmation of new accounts is {} (app.email-verification={})",
                verificationRequired() ? "REQUIRED" : "not required", this.verificationMode);
    }

    /** The mail sender, or null when SMTP is not configured (an empty SPRING_MAIL_HOST counts as not configured). */
    private JavaMailSender configuredSender() {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender instanceof JavaMailSenderImpl impl && (impl.getHost() == null || impl.getHost().isBlank())) {
            return null;
        }
        return sender;
    }

    public boolean mailEnabled() {
        return configuredSender() != null;
    }

    /** Must a new student confirm the e-mail address before signing in? */
    public boolean verificationRequired() {
        return "true".equals(verificationMode) || ("auto".equals(verificationMode) && mailEnabled());
    }

    public void sendResetLink(String email, String token, int validMinutes) {
        send(email, "SDU DormFix: reset your password", "Password reset link", "/reset-password#token=" + token,
                "Hello,\n\nSomeone asked to reset the password of your SDU DormFix account.\n"
                        + "Open this link to choose a new one (valid for " + validMinutes + " minutes):\n\n%LINK%"
                        + "\n\nIf this was not you, just ignore this e-mail.\n");
    }

    public void sendVerificationLink(String email, String token, int validHours) {
        send(email, "SDU DormFix: confirm your e-mail", "E-mail confirmation link", "/verify-email#token=" + token,
                "Hello,\n\nSomeone created an SDU DormFix account with this e-mail address.\n"
                        + "Open this link to confirm that it is yours (valid for " + validHours + " hours):\n\n%LINK%"
                        + "\n\nIf this was not you, just ignore this e-mail and no account will be activated.\n");
    }

    private void send(String email, String subject, String logLabel, String path, String bodyWithLinkMarker) {
        String link = frontendUrl + path;
        JavaMailSender sender = configuredSender();
        if (sender == null) {
            log.info("E-mail is not configured. {} for {}: {}", logLabel, email, link);
            return;
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(from);
            msg.setTo(email);
            msg.setSubject(subject);
            msg.setText(bodyWithLinkMarker.replace("%LINK%", link));
            sender.send(msg);
        } catch (Exception e) {
            // Never tell the caller whether the address exists or whether mail worked.
            log.error("Could not send the \"{}\" e-mail to {}: {}", subject, email, e.getMessage());
        }
    }
}
