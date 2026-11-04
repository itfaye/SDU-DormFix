import { createContext, useCallback, useContext, useEffect, useState } from "react";
import { api, hasToken, setToken } from "./api.js";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [ready, setReady] = useState(!hasToken());

  useEffect(() => {
    if (!hasToken()) return;
    api("/auth/me")
      .then(setUser)
      .catch(() => setToken(null))
      .finally(() => setReady(true));
  }, []);

  useEffect(() => {
    const onLogout = () => setUser(null);
    window.addEventListener("dormfix:logout", onLogout);
    return () => window.removeEventListener("dormfix:logout", onLogout);
  }, []);

  const login = useCallback(async (email, password) => {
    const res = await api("/auth/login", { method: "POST", body: { email, password } });
    setToken(res.token);
    setUser(res.user);
    return res.user;
  }, []);

  const register = useCallback(async (data) => {
    const res = await api("/auth/register", { method: "POST", body: data });
    // With e-mail confirmation switched on there is no session yet: a link was sent first.
    if (res.status === "VERIFICATION_REQUIRED") return res;
    setToken(res.token);
    setUser(res.user);
    return res;
  }, []);

  // SDU ID + пароль -> либо сразу успех, либо просит код с почты
  const sduLogin = useCallback(async (sduId, password) => {
    const res = await api("/auth/sdu-login", { method: "POST", body: { sduId, password } });
    if (res.status === "SUCCESS") {
      setToken(res.token);
      setUser(res.user);
    }
    return res; // {status, pendingId, user?}
  }, []);

  const sduVerifyCode = useCallback(async (pendingId, code) => {
    const res = await api("/auth/sdu-verify-code", { method: "POST", body: { pendingId, code } });
    setToken(res.token);
    setUser(res.user);
    return res.user;
  }, []);

  const logout = useCallback(() => {
    setToken(null);
    setUser(null);
  }, []);

  return (
    <AuthContext.Provider value={{ user, setUser, ready, login, register, logout, sduLogin, sduVerifyCode }}>
      {children}
    </AuthContext.Provider>
  );
}

export const useAuth = () => useContext(AuthContext);
