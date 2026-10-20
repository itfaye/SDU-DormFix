package kz.sdu.dormfix.service;

import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.config.JwtService;
import kz.sdu.dormfix.domain.Role;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final UserService userService;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, UserService userService) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        User u = users.findByEmailIgnoreCase(req.email().trim())
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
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
