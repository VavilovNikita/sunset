package com.sunsetbeach.security;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * Shared by {@link com.sunsetbeach.controller.AuthController}'s login rate limiting and the other
 * per-address limiters - they all key their buckets off the caller's address the same way.
 *
 * <p>Reads the <em>last</em> entry of {@code X-Forwarded-For}: the one written by the proxy
 * directly in front of this app, never by the caller. Two things sit in front of it: the host
 * nginx on {@code /api/}, whose {@code $proxy_add_x_forwarded_for} <em>appends</em> the address it
 * saw to whatever the caller sent, and the Next.js server, which sends a single value (the
 * visitor's {@code X-Real-IP}). The first entry used to be read - with the appending nginx that
 * is the caller's own text, so rotating it gave a password-guessing run a fresh bucket per
 * request (audit finding H2). The last entry can be the Cloudflare edge or tunnel instead of the
 * visitor, which puts more people in one bucket - never a bypass.
 *
 * <p>An IPv6 address counts as its /64: one connection is given at least that many addresses, so a
 * bucket per address would be a fresh bucket per request.
 */
public final class ClientIpResolver {

    private static final Pattern IPV6_LITERAL = Pattern.compile("[0-9a-fA-F:.]+");

    private ClientIpResolver() {
    }

    public static String resolve(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String[] hops = forwarded.split(",");
            String last = hops[hops.length - 1].trim();
            if (!last.isEmpty()) {
                return network(last);
            }
        }
        return network(request.getRemoteAddr());
    }

    /** The /64 of an IPv6 literal; anything else (IPv4, unreadable text) unchanged. Never asks DNS. */
    static String network(String address) {
        if (address == null || !address.contains(":") || !IPV6_LITERAL.matcher(address).matches()) {
            return address;
        }
        try {
            byte[] bytes = InetAddress.getByName(address).getAddress();
            if (bytes.length == 4) {
                return InetAddress.getByAddress(bytes).getHostAddress();
            }
            Arrays.fill(bytes, 8, 16, (byte) 0);
            return InetAddress.getByAddress(bytes).getHostAddress() + "/64";
        } catch (UnknownHostException e) {
            return address;
        }
    }
}
