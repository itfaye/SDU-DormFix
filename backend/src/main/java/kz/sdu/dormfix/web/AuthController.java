package kz.sdu.dormfix.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        return auth.login(req, ClientIp.of(http));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterResponse register(@Valid @RequestBody RegisterRequest req, HttpServletRequest http) {
        return auth.register(req, ClientIp.of(http));
    }

    @PostMapping("/verify-email")
    public void verifyEmail(@Valid @RequestBody VerifyEmailRequest req) {
        auth.verifyEmail(req.token());
    }

    @PostMapping("/resend-verification")
    public void resendVerification(@Valid @RequestBody ResendVerificationRequest req, HttpServletRequest http) {
        auth.resendConfirmation(req.email(), ClientIp.of(http));
    }

    @PostMapping("/sdu-login")
    public SduAuthResponse sduLogin(@Valid @RequestBody SduLoginRequest req, HttpServletRequest http) {
        return auth.sduLogin(req, ClientIp.of(http));
    }

    @PostMapping("/sdu-verify-code")
    public SduAuthResponse sduVerifyCode(@Valid @RequestBody SduVerifyRequest req) {
        return auth.sduVerifyCode(req);
    }

    @PostMapping("/forgot-password")
    public void forgotPassword(@Valid @RequestBody ForgotPasswordRequest req, HttpServletRequest http) {
        auth.forgotPassword(req.email(), ClientIp.of(http));
    }

    @PostMapping("/reset-password")
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        auth.resetPassword(req.token(), req.newPassword());
    }

    @PostMapping("/change-password")
    public AuthResponse changePassword(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody ChangePasswordRequest req,
                                       HttpServletRequest http) {
        return auth.changePassword(me, req, ClientIp.of(http));
    }

    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal AuthUser me) {
        return auth.me(me);
    }

    @PutMapping("/profile")
    public UserDto updateProfile(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody ProfileUpdate dto) {
        return auth.updateProfile(me, dto);
    }
}