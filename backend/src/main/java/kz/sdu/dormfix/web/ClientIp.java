package kz.sdu.dormfix.web;

import jakarta.servlet.http.HttpServletRequest;

import java.net.InetAddress;

/**
 * The address a request really came from. Behind our own nginx every request arrives from the proxy, which puts the
 * visitor into X-Real-IP; that header is believed only when the direct peer is a local or private address, so a
 * stranger connecting straight to the backend cannot fake it.
 */
public final class ClientIp {

    private ClientIp() {}

    public static String of(HttpServletRequest request) {
        String peer = request.getRemoteAddr();
        String forwarded = request.getHeader("X-Real-IP");
        if (forwarded != null && !forwarded.isBlank() && isPrivate(peer)) return forwarded.trim();
        return peer;
    }

    private static boolean isPrivate(String address) {
        try {
            InetAddress a = InetAddress.getByName(address);
            return a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress();
        } catch (Exception e) {
            return false;
        }
    }
}
