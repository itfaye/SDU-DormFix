package kz.sdu.dormfix.service;

import kz.sdu.dormfix.auth.AuthProvider;
import kz.sdu.dormfix.auth.LoginOutcome;
import kz.sdu.dormfix.auth.SduProfile;
import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.config.JwtService;
import kz.sdu.dormfix.domain.Role;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.repository.PasswordResetTokenRepository;
import kz.sdu.dormfix.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@Transactional
public class AuthService {

    private static final int RESET_VALID_MINUTES = 30;
    static final String DEACTIVATED = "This account is deactivated. Please contact the dormitory office.";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final UserService userService;
    private final AuthProvider sduAuthProvider;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordResetMailer mailer;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt,
                        UserService userService, AuthProvider sduAuthProvider,
                        PasswordResetTokenRepository resetTokens, PasswordResetMailer mailer) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.userService = userService;
        this.sduAuthProvider = sduAuthProvider;
        this.resetTokens = resetTokens;
        this.mailer = mailer;
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        User u = users.findByEmailIgnoreCase(req.email().trim())
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        if (!u.isActive()) throw ApiException.forbidden(DEACTIVATED);
        return new AuthResponse(jwt.createToken(u), Mapper.user(u));
    }

    /** Self-registration is for students only; workers and admins are created by the dormitory office. */
    public AuthResponse register(RegisterRequest req) {
        if (users.existsByEmailIgnoreCase(req.email().trim())) {
            throw ApiException.conflict("An account with this email already exists");
        }
        User u = new User();
        u.setFullName(req.fullName().trim());
        u.setEmail(req.email().trim().toLowerCase());
        u.setPasswordHash(encoder.encode(req.password()));
        u.setRole(Role.STUDENT);
        u.setDorm(req.dorm().trim());
        u.setRoom(req.room().trim());
        u = users.save(u);
        return new AuthResponse(jwt.createToken(u), Mapper.user(u));
    }

    public SduAuthResponse sduLogin(SduLoginRequest req) {
        LoginOutcome outcome = sduAuthProvider.login(req.sduId().trim(), req.password());
        if (outcome instanceof LoginOutcome.Success s) {
            return issueSduToken(s.profile());
        }
        if (outcome instanceof LoginOutcome.TwoFactorRequired t) {
            return new SduAuthResponse("TWO_FACTOR_REQUIRED", null, t.pendingId(), null);
        }
        throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid SDU ID or password");
    }

    public SduAuthResponse sduVerifyCode(SduVerifyRequest req) {
        SduProfile profile = sduAuthProvider.verifyCode(req.pendingId(), req.code())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid or expired code"));
        return issueSduToken(profile);
    }

    private SduAuthResponse issueSduToken(SduProfile profile) {
        User u = users.findBySduId(profile.sduId()).orElseGet(User::new);
        boolean isNew = u.getId() == null;
        // Workers and administrators are accounts of the dormitory office, not SDU students.
        if (!isNew && u.getRole() != Role.STUDENT) {
            throw ApiException.forbidden("Workers and administrators sign in with their e-mail and password");
        }
        if (!isNew && !u.isActive()) throw ApiException.forbidden(DEACTIVATED);

        u.setFullName((profile.firstName() + " " + profile.lastName()).trim());
        u.setSduId(profile.sduId());
        if (isNew) {
            u.setRole(Role.STUDENT);
            u.setEmail(profile.sduId() + "@sdu.placeholder");
            u.setPasswordHash(encoder.encode(UUID.randomUUID().toString()));
        }
        u = users.save(u);
        return new SduAuthResponse("SUCCESS", jwt.createToken(u), null, Mapper.user(u));
    }

    public void forgotPassword(String email) {
        // Accounts created through "Sign in with SDU ID" have no DormFix password (the SDU portal checks it),
        // and their e-mail is only a placeholder, so there is nothing to reset here: they use the portal.
        users.findByEmailIgnoreCase(email.trim()).filter(u -> u.getSduId() == null && u.isActive()).ifPresent(u -> {
            String token = UUID.randomUUID().toString();
            kz.sdu.dormfix.domain.PasswordResetToken t = new kz.sdu.dormfix.domain.PasswordResetToken();
            t.setToken(token);
            t.setUser(u);
            t.setExpiresAt(Instant.now().plus(Duration.ofMinutes(RESET_VALID_MINUTES)));
            resetTokens.save(t);
            mailer.sendResetLink(u.getEmail(), token, RESET_VALID_MINUTES);
        });
    }

    public void resetPassword(String token, String newPassword) {
        kz.sdu.dormfix.domain.PasswordResetToken t = resetTokens.findByToken(token)
                .filter(x -> !x.isUsed() && x.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> ApiException.badRequest("This reset link is invalid or has expired"));
        t.getUser().setPasswordHash(encoder.encode(newPassword));
        t.setUsed(true);
    }

    @Transactional(readOnly = true)
    public UserDto me(AuthUser me) {
        return Mapper.user(userService.get(me.id()));
    }

    public UserDto updateProfile(AuthUser me, ProfileUpdate dto) {
        User u = userService.get(me.id());
        u.setFullName(dto.fullName().trim());
        if (u.getRole() == Role.STUDENT) {
            if (dto.dorm() == null || dto.dorm().isBlank() || dto.room() == null || dto.room().isBlank()) {
                throw ApiException.badRequest("Dorm and room are required for students");
            }
            u.setDorm(dto.dorm().trim());
            u.setRoom(dto.room().trim());
        }
        return Mapper.user(u);
    }
}