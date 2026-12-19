package com.sunsetbeach.service;

import com.sunsetbeach.error.BadRequestException;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The SSRF guard of "photo from a link" - the mirror image of {@code LanAddressGuard}: there the
 * server may reach only private addresses, here only public ones. A link is accepted only when it
 * is {@code https} on the default port, has no user-info, its host is on the fixed list
 * {@code app.menu-images.allowed-hosts} and <em>every</em> address the host resolves to is public.
 * The caller then connects to the returned address, not to the name, so a DNS answer that changes
 * after the check has nothing left to change. Messages are in our own words.
 */
@Component
public class RemoteImageGuard {

    public static final String HOST_NOT_ALLOWED = "This site is not allowed for photos";

    /** What a checked link resolves to: connect to {@code address}, send {@code host} as name. */
    public record Target(String host, InetAddress address, String pathAndQuery) {}

    /** Test seam: turns a host into addresses (DNS). */
    @FunctionalInterface
    interface Resolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private final List<String> allowedHosts;
    private final Resolver resolver;

    @Autowired
    public RemoteImageGuard(@Value("${app.menu-images.allowed-hosts:}") String allowedHosts) {
        this(allowedHosts, InetAddress::getAllByName);
    }

    RemoteImageGuard(String allowedHosts, Resolver resolver) {
        this.allowedHosts = Arrays.stream(allowedHosts == null ? new String[0] : allowedHosts.split(","))
                .map(h -> h.trim().toLowerCase(Locale.ROOT))
                .filter(h -> !h.isEmpty())
                .toList();
        this.resolver = resolver;
    }

    public Target check(String link) {
        URI uri;
        try {
            uri = new URI(link == null ? "" : link.trim());
        } catch (URISyntaxException e) {
            throw new BadRequestException("The link is not a valid address");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new BadRequestException("Only https links are allowed for photos");
        }
        String host = uri.getHost();
        if (host == null || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)) {
            throw new BadRequestException(HOST_NOT_ALLOWED);
        }
        host = host.toLowerCase(Locale.ROOT);
        if (!allowedHosts.contains(host)) {
            throw new BadRequestException(HOST_NOT_ALLOWED);
        }
        InetAddress[] addresses;
        try {
            addresses = resolver.resolve(host);
        } catch (UnknownHostException | RuntimeException e) {
            throw new BadRequestException("The image could not be downloaded");
        }
        if (addresses == null || addresses.length == 0) {
            throw new BadRequestException("The image could not be downloaded");
        }
        InetAddress chosen = null;
        for (InetAddress address : addresses) {
            if (!isPublic(address)) {
                throw new BadRequestException(HOST_NOT_ALLOWED);
            }
            // Prefer IPv4: simplest path on a host that may have no IPv6 route.
            if (chosen == null || (address instanceof Inet4Address && !(chosen instanceof Inet4Address))) {
                chosen = address;
            }
        }
        String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        if (uri.getRawQuery() != null) {
            path += "?" + uri.getRawQuery();
        }
        return new Target(host, chosen, path);
    }

    static boolean isPublic(InetAddress address) {
        if (address.isLoopbackAddress() || address.isLinkLocalAddress() || address.isAnyLocalAddress()
                || address.isMulticastAddress() || address.isSiteLocalAddress()) {
            return false;
        }
        byte[] b = address.getAddress();
        if (address instanceof Inet4Address) {
            return isPublicV4(b[0] & 0xFF, b[1] & 0xFF, b[2] & 0xFF);
        }
        if (address instanceof Inet6Address) {
            if ((b[0] & 0xFE) == 0xFC) { // fc00::/7 unique local
                return false;
            }
            boolean mapped = true; // ::ffff:a.b.c.d and the deprecated ::a.b.c.d
            for (int i = 0; i < 10; i++) {
                mapped &= b[i] == 0;
            }
            if (mapped && ((b[10] == (byte) 0xFF && b[11] == (byte) 0xFF) || (b[10] == 0 && b[11] == 0))) {
                return isPublicV4(b[12] & 0xFF, b[13] & 0xFF, b[14] & 0xFF);
            }
            return true;
        }
        return false;
    }

    private static boolean isPublicV4(int a, int b, int c) {
        return !(a == 0 || a == 10 || a == 127
                || (a == 100 && b >= 64 && b <= 127) // carrier-grade NAT
                || (a == 169 && b == 254)
                || (a == 172 && b >= 16 && b <= 31)
                || (a == 192 && b == 168)
                || (a == 192 && b == 0 && c == 0) // IETF protocol assignments
                || (a == 198 && (b == 18 || b == 19)) // benchmarking
                || a >= 224); // multicast and reserved
    }
}
