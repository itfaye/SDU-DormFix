package kz.sdu.dormfix;

import com.fasterxml.jackson.databind.ObjectMapper;
import kz.sdu.dormfix.auth.AuthProvider;
import kz.sdu.dormfix.domain.EmailVerificationToken;
import kz.sdu.dormfix.repository.EmailVerificationTokenRepository;
import kz.sdu.dormfix.repository.PasswordResetTokenRepository;
import kz.sdu.dormfix.repository.UserRepository;
import kz.sdu.dormfix.service.TokenHasher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * New students must confirm their e-mail before signing in (switched on here with app.email-verification=true).
 * Runs on its own in-memory database so it cannot disturb the other tests.
 */
@SpringBootTest(properties = {
        "app.email-verification=true",
        "spring.datasource.url=jdbc:h2:mem:confirmdb;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class EmailConfirmationTests {

    private static final String PASSWORD = "secret-pass-1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired EmailVerificationTokenRepository verificationTokens;
    @Autowired PasswordResetTokenRepository resetTokens;
    @MockBean AuthProvider sduPortal;

    private ResultActions register(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"New Student\",\"email\":\"" + email + "\",\"password\":\"" + password
                        + "\",\"dorm\":\"A\",\"room\":\"101\"}"));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private String email() {
        return "confirm" + System.nanoTime() + "@sdu.edu.kz";
    }

    /** The link in the mail carries a random token that is not stored, so tests put one with a known value in. */
    private void giveLink(String email, String token, Instant expires) {
        EmailVerificationToken t = new EmailVerificationToken();
        t.setToken(TokenHasher.sha256(token));
        t.setUser(users.findByEmailIgnoreCase(email).orElseThrow());
        t.setExpiresAt(expires);
        verificationTokens.save(t);
    }

    private ResultActions confirm(String token) throws Exception {
        return mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\"}"));
    }

    @Test
    void newStudentCannotSignInUntilTheEmailIsConfirmed() throws Exception {
        String email = email();
        long linksBefore = verificationTokens.count();
        register(email, PASSWORD).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("VERIFICATION_REQUIRED"))
                .andExpect(jsonPath("$.token").doesNotExist());
        assertEquals(linksBefore + 1, verificationTokens.count(), "a confirmation link was prepared");

        // right password, but not confirmed yet
        login(email, PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("confirm your e-mail")));
        // a wrong password still looks like any wrong password: nobody learns the account is waiting
        login(email, "wrong-password-1").andExpect(status().isUnauthorized());

        giveLink(email, "confirm-link-1", Instant.now().plusSeconds(3600));
        confirm("confirm-link-1").andExpect(status().isOk());
        login(email, PASSWORD).andExpect(status().isOk());

        // the link works once
        confirm("confirm-link-1").andExpect(status().isBadRequest());
    }

    @Test
    void expiredOrUnknownLinksAreRefused() throws Exception {
        String email = email();
        register(email, PASSWORD).andExpect(status().isCreated());
        giveLink(email, "expired-link", Instant.now().minusSeconds(5));
        confirm("expired-link").andExpect(status().isBadRequest());
        confirm("never-issued").andExpect(status().isBadRequest());
        login(email, PASSWORD).andExpect(status().isForbidden());
    }

    @Test
    void aStrangerCannotBlockSomeonesAddressByRegisteringItFirst() throws Exception {
        String victim = email();
        register(victim, "stranger-pass-1").andExpect(status().isCreated());     // never confirmed
        // the real owner registers with the same address: it replaces the unconfirmed attempt
        register(victim, PASSWORD).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("VERIFICATION_REQUIRED"));
        giveLink(victim, "owner-link", Instant.now().plusSeconds(3600));
        confirm("owner-link").andExpect(status().isOk());
        login(victim, "stranger-pass-1").andExpect(status().isUnauthorized());
        login(victim, PASSWORD).andExpect(status().isOk());
        // now it is confirmed, nobody can register it again
        register(victim, "another-pass-2").andExpect(status().isConflict());
    }

    @Test
    void resendingAnswersTheSameForEveryAddress() throws Exception {
        String email = email();
        register(email, PASSWORD).andExpect(status().isCreated());
        for (String e : new String[]{email, "nobody-at-all@sdu.edu.kz", "maya.chen@sdu.edu.kz"}) {
            mvc.perform(post("/api/auth/resend-verification").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + e + "\"}"))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void resettingThePasswordAlsoConfirmsTheAddress() throws Exception {
        String email = email();
        register(email, PASSWORD).andExpect(status().isCreated());
        kz.sdu.dormfix.domain.PasswordResetToken t = new kz.sdu.dormfix.domain.PasswordResetToken();
        t.setToken(TokenHasher.sha256("reset-link-for-unconfirmed"));
        t.setUser(users.findByEmailIgnoreCase(email).orElseThrow());
        t.setExpiresAt(Instant.now().plusSeconds(600));
        resetTokens.save(t);
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"reset-link-for-unconfirmed\",\"newPassword\":\"Brand-new-pass-1\"}"))
                .andExpect(status().isOk());
        login(email, "Brand-new-pass-1").andExpect(status().isOk());
    }

    @Test
    void existingAndOfficeAccountsAreNotAffected() throws Exception {
        login("maya.chen@sdu.edu.kz", "password123").andExpect(status().isOk());
        login("admin@sdu.edu.kz", "password123").andExpect(status().isOk());
        login("timur.abenov@sdu.edu.kz", "password123").andExpect(status().isOk());
    }
}
