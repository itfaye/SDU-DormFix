package kz.sdu.dormfix.config;

import kz.sdu.dormfix.domain.Role;

/** The signed-in user, taken from the JWT. Available in controllers via @AuthenticationPrincipal. */
public record AuthUser(Long id, Role role, String name, int tokenVersion) {

    public boolean isAdmin() { return role == Role.ADMIN; }

    public boolean isWorker() { return role == Role.WORKER; }

    public boolean isStudent() { return role == Role.STUDENT; }
}
