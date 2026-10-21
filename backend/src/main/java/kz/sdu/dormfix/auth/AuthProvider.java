package kz.sdu.dormfix.auth;

import java.util.Optional;

public interface AuthProvider {
    LoginOutcome login(String sduId, String password);
    Optional<SduProfile> verifyCode(String pendingId, String code);
}
