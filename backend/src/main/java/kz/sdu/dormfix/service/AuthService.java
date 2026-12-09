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
import kz.sdu.dormfix.repository.EmailVerificationTokenRepository;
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
    private static final int VERIFY_VALID_HOURS = 24;
    static final String DEACTIVATED = "This account is deactivated. Please contact the dormitory office.";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final UserService userService;
    private final AuthProvider sduAuthProvider;
    private final PasswordResetTokenRepository resetTokens;
    private final AccountMailer mailer;
    private final AuthGuard guard;
    private final EmailVerificationTokenRepository verificationTokens;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt,
                        UserService userService, AuthProvider sduAuthProvider,
                        PasswordResetTokenRepository resetTokens, AccountMailer mailer, AuthGuard guard,
                        EmailVerificationTokenRepository verificationTokens) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.userService = userService;
        this.sduAuthProvider = sduAuthProvider;
        this.resetTokens = resetTokens;
        this.mailer = mailer;
        this.guard = guard;
        this.verificationTokens = verificationTokens;
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req, String address) {
        String email = req.email().trim();
        guard.checkSignIn("login", email, address);
        User u = users.findByEmailIgnoreCase(email)
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElse(null);
        if (u == null) {
            guard.signInFailed("login", email, address);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        guard.signInSucceeded("login", email, address);
        if (!u.isActive()) throw ApiException.forbidden(DEACTIVATED);
        if (!u.isEmailVerified()) {
            throw ApiException.forbidden("Please confirm your e-mail address first. We sent you a link when you registered.");
        }
        return new AuthResponse(jwt.createToken(u), Mapper.user(u));
    }

    /** Self-registration is for students only; workers and admins are created by the dormitory office. */
    public RegisterResponse register(RegisterRequest req, String address) {
        String email = req.email().trim().toLowerCase();
        PasswordPolicy.check(req.password(), email, "password");
        boolean confirm = mailer.verificationRequired();

        User u = users.findByEmailIgnoreCase(email).orElse(null);
        if (u != null) {
            // A registration nobody confirmed proved nothing about who owns the address, so registering again with
            // it replaces that attempt (otherwise a stranger could block someone's own address). A confirmed
            // account, or one of the dormitory office, is never touched.
            if (u.isEmailVerified() || u.getRole() != Role.STUDENT) {
                throw ApiException.conflict("An account with this email already exists").forField("email");
            }
            verificationTokens.deleteByUserId(u.getId());
        } else {
            u = new User();
            u.setEmail(email);
            u.setRole(Role.STUDENT);
        }
        u.setFullName(req.fullName().trim());
        u.setPasswordHash(encoder.encode(req.password()));
        kz.sdu.dormfix.domain.Gender gender = req.gender() == null || req.gender().isBlank()
                ? Locations.genderOfBlock(Locations.dorm(req.dorm())) : kz.sdu.dormfix.domain.Gender.valueOf(req.gender());
        u.setGender(gender);
        u.setDorm(Locations.dormFor(gender, req.dorm()));
        u.setRoom(Locations.livingRoom(req.room()));
        u.setEmailVerified(!confirm);
        u = users.save(u);

        if (confirm) {
            sendConfirmation(u, address);
            return new RegisterResponse("VERIFICATION_REQUIRED", null, null);
        }
        return new RegisterResponse("SUCCESS", jwt.createToken(u), Mapper.user(u));
    }

    /** Sends a fresh confirmation link (limited per address, silently). */
    private void sendConfirmation(User u, String address) {
        if (!guard.allowMail("verify", u.getEmail(), address)) return;
        String token = UUID.randomUUID().toString();
        kz.sdu.dormfix.domain.EmailVerificationToken t = new kz.sdu.dormfix.domain.EmailVerificationToken();
        t.setToken(TokenHasher.sha256(token));
        t.setUser(u);
        t.setExpiresAt(Instant.now().plus(Duration.ofHours(VERIFY_VALID_HOURS)));
        verificationTokens.save(t);
        mailer.sendVerificationLink(u.getEmail(), token, VERIFY_VALID_HOURS);
    }

    /** Always answers the same, whether or not the address is registered. */
    public void resendConfirmation(String email, String address) {
        users.findByEmailIgnoreCase(email.trim())
                .filter(u -> !u.isEmailVerified() && u.getRole() == Role.STUDENT && u.getSduId() == null)
                .ifPresent(u -> sendConfirmation(u, address));
    }

    public void verifyEmail(String token) {
        kz.sdu.dormfix.domain.EmailVerificationToken t = verificationTokens.findByToken(TokenHasher.sha256(token))
                .filter(x -> !x.isUsed() && x.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> ApiException.badRequest("This confirmation link is invalid or has expired"));
        t.getUser().setEmailVerified(true);
        t.setUsed(true);
    }

    public SduAuthResponse sduLogin(SduLoginRequest req, String address) {
        // Every try is a real request to the university portal, so guessing is limited here, not only there.
        String sduId = req.sduId().trim();
        guard.checkSignIn("sdu", sduId, address);
        LoginOutcome outcome = sduAuthProvider.login(sduId, req.password());
        if (outcome instanceof LoginOutcome.Success s) {
            guard.signInSucceeded("sdu", sduId, address);
            return issueSduToken(s.profile());
        }
        if (outcome instanceof LoginOutcome.TwoFactorRequired t) {
            return new SduAuthResponse("TWO_FACTOR_REQUIRED", null, t.pendingId(), null);
        }
        guard.signInFailed("sdu", sduId, address);
        throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid SDU ID or password");
    }

    public SduAuthResponse sduVerifyCode(SduVerifyRequest req) {
        guard.checkCode(req.pendingId());
        SduProfile profile = sduAuthProvider.verifyCode(req.pendingId(), req.code()).orElse(null);
        if (profile == null) {
            guard.codeFailed(req.pendingId());
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid or expired code");
        }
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

    public void forgotPassword(String email, String address) {
        // Too many requests are ignored without a word: the caller always gets the same neutral answer.
        if (!guard.allowMail("reset", email, address)) return;
        // Accounts created through "Sign in with SDU ID" have no DormFix password (the SDU portal checks it),
        // and their e-mail is only a placeholder, so there is nothing to reset here: they use the portal.
        users.findByEmailIgnoreCase(email.trim()).filter(u -> u.getSduId() == null && u.isActive()).ifPresent(u -> {
            String token = UUID.randomUUID().toString();
            kz.sdu.dormfix.domain.PasswordResetToken t = new kz.sdu.dormfix.domain.PasswordResetToken();
            t.setToken(TokenHasher.sha256(token)); // only the hash is stored; the link carries the real token
            t.setUser(u);
            t.setExpiresAt(Instant.now().plus(Duration.ofMinutes(RESET_VALID_MINUTES)));
            resetTokens.save(t);
            mailer.sendResetLink(u.getEmail(), token, RESET_VALID_MINUTES);
        });
    }

    public void resetPassword(String token, String newPassword) {
        kz.sdu.dormfix.domain.PasswordResetToken t = resetTokens.findByToken(TokenHasher.sha256(token))
                .filter(x -> !x.isUsed() && x.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> ApiException.badRequest("This reset link is invalid or has expired"));
        PasswordPolicy.check(newPassword, t.getUser().getEmail(), "newPassword");
        t.getUser().setPasswordHash(encoder.encode(newPassword));
        // Sessions opened before the reset (maybe by whoever knew the old password) stop working.
        t.getUser().setTokenVersion(t.getUser().getTokenVersion() + 1);
        t.getUser().setEmailVerified(true); // the reset link reached the mailbox, which proves it is theirs
        t.setUsed(true);
    }

    /**
     * Changes the signed-in user's own password. Answers 400 (not 401) for a wrong current password, because the
     * website signs a user out on 401. Every other session is closed; the caller gets a fresh token to stay signed in.
     */
    public AuthResponse changePassword(AuthUser me, ChangePasswordRequest req, String address) {
        User u = userService.get(me.id());
        if (u.getSduId() != null) {
            throw ApiException.badRequest("Your password is kept by SDU. Change it on the SDU portal.");
        }
        guard.checkSignIn("password", String.valueOf(u.getId()), address);
        if (!encoder.matches(req.currentPassword(), u.getPasswordHash())) {
            guard.signInFailed("password", String.valueOf(u.getId()), address);
            throw ApiException.badRequest("The current password is not correct").forField("currentPassword");
        }
        guard.signInSucceeded("password", String.valueOf(u.getId()), address);
        PasswordPolicy.check(req.newPassword(), u.getEmail(), "newPassword");
        if (req.newPassword().equals(req.currentPassword())) {
            throw ApiException.badRequest("Choose a password different from the current one").forField("newPassword");
        }
        u.setPasswordHash(encoder.encode(req.newPassword()));
        u.setTokenVersion(u.getTokenVersion() + 1);
        return new AuthResponse(jwt.createToken(u), Mapper.user(u));
    }

    @Transactional(readOnly = true)
    public UserDto me(AuthUser me) {
        return Mapper.user(userService.get(me.id()));
    }

    public UserDto updateProfile(AuthUser me, ProfileUpdate dto) {
        User u = userService.get(me.id());
        u.setFullName(dto.fullName().trim());
        u.setPhone(dto.phone() == null || dto.phone().isBlank() ? null : dto.phone().trim());
        if (u.getRole() == Role.STUDENT) {
            if (dto.dorm() == null || dto.dorm().isBlank() || dto.room() == null || dto.room().isBlank()) {
                throw ApiException.badRequest("Dorm and room are required for students");
            }
            boolean hasHome = u.getDorm() != null && !u.getDorm().isBlank();
            if (dto.gender() != null && !dto.gender().isBlank()) {
                kz.sdu.dormfix.domain.Gender g = kz.sdu.dormfix.domain.Gender.valueOf(dto.gender());
                if (Locations.genderOf(u) != null && Locations.genderOf(u) != g) {
                    throw ApiException.badRequest("Gender cannot be changed here. Please contact the dormitory office.").forField("gender");
                }
                u.setGender(g);
            }
            String newDorm = Locations.dorm(dto.dorm());
            String newRoom = Locations.livingRoom(dto.room());
            if (hasHome) {
                if (!newDorm.equals(u.getDorm()) || !newRoom.equals(u.getRoom())) {
                    throw ApiException.badRequest("To move to another room, send a room change request. The dormitory office will confirm it.");
                }
            } else {
                u.setDorm(Locations.dormFor(Locations.genderOf(u), newDorm));
                u.setRoom(newRoom);
                if (u.getGender() == null) u.setGender(Locations.genderOfBlock(u.getDorm()));
            }
        }
        return Mapper.user(u);
    }
}