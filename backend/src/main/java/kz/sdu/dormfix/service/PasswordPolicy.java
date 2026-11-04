package kz.sdu.dormfix.service;

import kz.sdu.dormfix.exception.ApiException;

import java.util.Locale;
import java.util.Set;

/** Beyond the 8-character minimum (checked by validation): refuse the passwords people try first. */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;

    private static final Set<String> COMMON = Set.of(
            "password", "password1", "password12", "password123", "passw0rd", "12345678", "123456789", "1234567890",
            "123123123", "11111111", "00000000", "qwertyui", "qwerty123", "qwertyuiop", "abcd1234", "abc12345",
            "iloveyou", "admin123", "letmein1", "welcome1", "sdu12345", "sduuniversity", "dormfix1", "dormfix123");

    private PasswordPolicy() {}

    /** @param field the request field holding the password ("password" or "newPassword"), so the form can show the message there */
    public static void check(String password, String email, String field) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw ApiException.badRequest("Use at least " + MIN_LENGTH + " characters for the password").forField(field);
        }
        String p = password.toLowerCase(Locale.ROOT);
        String local = email == null ? "" : email.toLowerCase(Locale.ROOT).split("@")[0];
        boolean oneChar = p.chars().distinct().count() == 1;
        if (COMMON.contains(p) || oneChar || (!local.isEmpty() && p.equals(local))) {
            throw ApiException.badRequest("This password is too easy to guess. Choose a less common one").forField(field);
        }
    }
}
