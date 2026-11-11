import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError, api, download, hasToken, setToken } from "./api.js";

const reply = (status, body, type = "application/json") =>
  Promise.resolve(new Response(body === undefined ? null : typeof body === "string" ? body : JSON.stringify(body),
    { status, headers: { "content-type": type } }));

beforeEach(() => {
  setToken(null);
  vi.stubGlobal("fetch", vi.fn());
});
afterEach(() => vi.unstubAllGlobals());

describe("api()", () => {
  it("sends the token and a JSON body, and returns the JSON answer", async () => {
    setToken("abc");
    fetch.mockReturnValue(reply(200, { ok: true }));
    const out = await api("/requests", { method: "POST", body: { title: "Leak" } });

    expect(out).toEqual({ ok: true });
    const [url, init] = fetch.mock.calls[0];
    expect(url).toBe("/api/requests");
    expect(init.method).toBe("POST");
    expect(init.headers.Authorization).toBe("Bearer abc");
    expect(init.headers["Content-Type"]).toBe("application/json");
    expect(init.body).toBe('{"title":"Leak"}');
  });

  it("does not send a token or a content type when there is none", async () => {
    fetch.mockReturnValue(reply(200, []));
    await api("/categories");
    expect(fetch.mock.calls[0][1].headers).toEqual({});
  });

  it("returns null for 204 answers", async () => {
    fetch.mockReturnValue(Promise.resolve(new Response(null, { status: 204 })));
    expect(await api("/x", { method: "DELETE" })).toBeNull();
  });

  it("turns an error answer into an ApiError with the server message and field errors", async () => {
    fetch.mockReturnValue(reply(400, { message: "Check the form", fieldErrors: { password: "Too easy to guess" } }));
    const err = await api("/auth/register", { method: "POST", body: {} }).catch((e) => e);

    expect(err).toBeInstanceOf(ApiError);
    expect(err.message).toBe("Check the form");
    expect(err.status).toBe(400);
    expect(err.fields).toEqual({ password: "Too easy to guess" });
  });

  it("falls back to a generic message when the error is not JSON", async () => {
    fetch.mockReturnValue(reply(502, "<html>Bad gateway</html>", "text/html"));
    const err = await api("/x").catch((e) => e);
    expect(err.message).toBe("Request failed (502)");
    expect(err.fields).toEqual({});
  });

  it("says the server cannot be reached when the network fails", async () => {
    fetch.mockRejectedValue(new TypeError("Failed to fetch"));
    await expect(api("/x")).rejects.toThrow("Can't reach the server");
  });

  it("signs the user out when the token is rejected", async () => {
    setToken("expired");
    const onLogout = vi.fn();
    window.addEventListener("dormfix:logout", onLogout);
    fetch.mockReturnValue(reply(401, { message: "Please sign in" }));

    await expect(api("/requests")).rejects.toThrow("Please sign in");
    expect(hasToken()).toBe(false);
    expect(onLogout).toHaveBeenCalledTimes(1);
    window.removeEventListener("dormfix:logout", onLogout);
  });

  it("does not treat a wrong password as an expired session", async () => {
    const onLogout = vi.fn();
    window.addEventListener("dormfix:logout", onLogout);
    fetch.mockReturnValue(reply(401, { message: "Wrong e-mail or password" }));

    await expect(api("/auth/login", { method: "POST", body: {} })).rejects.toThrow("Wrong e-mail or password");
    expect(onLogout).not.toHaveBeenCalled();
    window.removeEventListener("dormfix:logout", onLogout);
  });
});

describe("token storage", () => {
  it("keeps the token in localStorage and removes it on sign-out", () => {
    setToken("t1");
    expect(localStorage.getItem("dormfix_token")).toBe("t1");
    expect(hasToken()).toBe(true);
    setToken(null);
    expect(localStorage.getItem("dormfix_token")).toBeNull();
  });
});

describe("download()", () => {
  it("fails with a readable message when the server refuses", async () => {
    fetch.mockReturnValue(reply(403, { message: "No access" }));
    await expect(download("/admin/students/export", "x.csv")).rejects.toThrow("Download failed");
  });
});
