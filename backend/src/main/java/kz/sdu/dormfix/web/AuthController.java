package kz.sdu.dormfix.web;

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
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return auth.register(req);
    }

    @PostMapping("/sdu-login")
    public SduAuthResponse sduLogin(@Valid @RequestBody SduLoginRequest req) {
        return auth.sduLogin(req);
    }

    @PostMapping("/sdu-verify-code")
    public SduAuthResponse sduVerifyCode(@Valid @RequestBody SduVerifyRequest req) {
        return auth.sduVerifyCode(req);
    }

    @PostMapping("/forgot-password")
    public void forgotPassword(@Valid @RequestBody ForgotPasswordRequest req) {
        auth.forgotPassword(req.email());
    }

    @PostMapping("/reset-password")
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        auth.resetPassword(req.token(), req.newPassword());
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