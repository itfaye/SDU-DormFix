package kz.sdu.dormfix.auth;

// ровно один из вариантов: либо сразу профиль, либо нужен код, либо неверный логин/пароль
public sealed interface LoginOutcome {
    record Success(SduProfile profile) implements LoginOutcome {}
    record TwoFactorRequired(String pendingId) implements LoginOutcome {}
    record Failed() implements LoginOutcome {}
}