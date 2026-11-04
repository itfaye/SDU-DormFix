package kz.sdu.dormfix.service;

import kz.sdu.dormfix.config.RateLimiter;
import kz.sdu.dormfix.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;

/**
 * Slows down password guessing (NFR-SEC) and mail flooding.
 * <ul>
 *   <li>Sign-in: after {@code login-max-attempts} failures for one account from one address, that pair is blocked
 *       until the oldest failure leaves the window. Other addresses can still sign in, so a stranger cannot lock
 *       an account out for its owner. A second, wider limit stops one address from trying many accounts.</li>
 *   <li>The limit counts unknown accounts exactly like known ones, so it does not reveal which e-mails exist.</li>
 *   <li>Mail (password reset, e-mail confirmation) is limited per address and per sender; going over the limit is
 *       silent for the caller, who always gets the same neutral answer.</li>
 * </ul>
 */
@Component
public class AuthGuard {

    private static final Duration MAIL_WINDOW = Duration.ofHours(1);

    private final RateLimiter limiter;
    private final int maxPerAccount;
    private final int maxPerAddress;
    private final Duration window;
    private final int mailPerEmail;
    private final int mailPerAddress;

    public AuthGuard(RateLimiter limiter,
                     @Value("${app.security.login-max-attempts:5}") int maxPerAccount,
                     @Value("${app.security.login-max-attempts-per-address:30}") int maxPerAddress,
                     @Value("${app.security.login-window-minutes:15}") int windowMinutes,
                     @Value("${app.security.mail-max-per-email:3}") int mailPerEmail,
                     @Value("${app.security.mail-max-per-address:20}") int mailPerAddress) {
        this.limiter = limiter;
        this.maxPerAccount = maxPerAccount;
        this.maxPerAddress = maxPerAddress;
        this.window = Duration.ofMinutes(windowMinutes);
        this.mailPerEmail = mailPerEmail;
        this.mailPerAddress = mailPerAddress;
    }

    private static String account(String scope, String identity, String address) {
        return scope + ":" + identity.trim().toLowerCase(Locale.ROOT) + "|" + address;
    }

    private static String address(String scope, String address) {
        return scope + "-address:" + address;
    }

    /** Throws 429 when this account/address has failed too often recently. Call before checking the password. */
    public void checkSignIn(String scope, String identity, String address) {
        long wait = Math.max(
                limiter.retryAfterSeconds(account(scope, identity, address), maxPerAccount, window),
                limiter.retryAfterSeconds(address(scope, address), maxPerAddress, window));
        if (wait > 0) {
            long minutes = Math.max(1, (wait + 59) / 60);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many failed attempts. Please try again in " + minutes + " minute" + (minutes == 1 ? "" : "s") + ".");
        }
    }

    public void signInFailed(String scope, String identity, String address) {
        limiter.record(account(scope, identity, address), window);
        limiter.record(address(scope, address), window);
    }

    public void signInSucceeded(String scope, String identity, String address) {
        limiter.clear(account(scope, identity, address));
    }

    /** A confirmation code may be guessed only a few times per pending sign-in. */
    public void checkCode(String pendingId) {
        long wait = limiter.retryAfterSeconds("code:" + pendingId, maxPerAccount, window);
        if (wait > 0) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many wrong codes. Please sign in again.");
    }

    public void codeFailed(String pendingId) {
        limiter.record("code:" + pendingId, window);
    }

    /** True if a mail of this kind may be sent now; counts it. Callers must not tell the user when it is false. */
    public boolean allowMail(String kind, String email, String address) {
        String byEmail = kind + ":" + email.trim().toLowerCase(Locale.ROOT);
        String byAddress = kind + "-address:" + address;
        if (limiter.retryAfterSeconds(byEmail, mailPerEmail, MAIL_WINDOW) > 0
                || limiter.retryAfterSeconds(byAddress, mailPerAddress, MAIL_WINDOW) > 0) {
            return false;
        }
        limiter.record(byEmail, MAIL_WINDOW);
        limiter.record(byAddress, MAIL_WINDOW);
        return true;
    }
}
