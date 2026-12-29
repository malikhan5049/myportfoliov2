package com.okta.developer.mfg.service.importer;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;

/**
 * Structural source-URL rule for {@code dataset_tier=CORE} rows: the URL must look like a specific offer page, not
 * a host root or a directory/aggregate/index page. This never calls the network; it is a pure path check.
 */
public final class SourceUrlPolicy {

    /** Path suffixes that name an index/directory listing rather than one offer page (case-insensitive). */
    public static final List<String> INDEX_PATH_SUFFIXES = List.of(
        "/offers",
        "/all-offers",
        "/special-offers",
        "/credit-cards/offers",
        "/card-offers1",
        "/offers.html",
        "/deals"
    );

    private SourceUrlPolicy() {}

    public static boolean isSpecificOfferPage(URI url) {
        if (url == null || url.getScheme() == null) {
            return false;
        }
        String scheme = url.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            return false;
        }
        String path = url.getPath();
        if (path == null) {
            return false;
        }
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if (path.isBlank()) {
            return false;
        }
        String lower = path.toLowerCase(Locale.ROOT);
        for (String suffix : INDEX_PATH_SUFFIXES) {
            if (lower.endsWith(suffix)) {
                return false;
            }
        }
        return true;
    }

    /**
     * SSRF guard for redirect targets: only absolute {@code http}/{@code https} URIs without credentials on hosts
     * whose addresses are publicly routable. Loopback ({@code 127.0.0.0/8}, {@code ::1}), link-local
     * ({@code 169.254.0.0/16}, {@code fe80::/10}), private ({@code 10/8}, {@code 172.16/12}, {@code 192.168/16},
     * {@code fc00::/7}) and unspecified ({@code 0.0.0.0}) addresses (and multicast/reserved ranges) are rejected
     * unless {@code allowPrivateTargets} is true. Hostnames are resolved via {@link InetAddress#getAllByName};
     * resolution failures fail closed.
     */
    public static boolean isSafeRedirectUri(URI target, boolean allowPrivateTargets) {
        if (target == null) {
            return false;
        }
        String scheme = target.getScheme();
        if (scheme == null) {
            return false;
        }
        scheme = scheme.toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            return false;
        }
        if (target.getUserInfo() != null) {
            return false;
        }
        String host = target.getHost();
        if (host == null || host.isBlank()) {
            return false;
        }
        if (allowPrivateTargets) {
            return true;
        }
        return isPublicHost(host);
    }

    private static boolean isPublicHost(String host) {
        String bareHost = host.trim();
        if (bareHost.startsWith("[") && bareHost.endsWith("]")) {
            bareHost = bareHost.substring(1, bareHost.length() - 1);
        }
        int zoneIndex = bareHost.indexOf('%');
        if (zoneIndex >= 0) {
            bareHost = bareHost.substring(0, zoneIndex);
        }
        if (bareHost.isEmpty()) {
            return false;
        }
        InetAddress[] addresses;
        try {
            if (isIpLiteral(bareHost)) {
                addresses = new InetAddress[] { InetAddress.getByName(bareHost) };
            } else {
                addresses = InetAddress.getAllByName(bareHost);
            }
        } catch (UnknownHostException | IllegalArgumentException e) {
            return false;
        }
        if (addresses == null || addresses.length == 0) {
            return false;
        }
        for (InetAddress address : addresses) {
            if (isDisallowedAddress(address)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isIpLiteral(String host) {
        if (host.indexOf(':') >= 0) {
            return true;
        }
        boolean numeric = true;
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (c != '.' && Character.digit(c, 10) < 0) {
                numeric = false;
                break;
            }
        }
        if (numeric) {
            return true;
        }
        boolean hex = true;
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (Character.digit(c, 16) < 0) {
                hex = false;
                break;
            }
        }
        // Bare numeric/hex single-label hosts (e.g. 2130706433, 7f000001) are alternate IPv4 notations.
        return hex && host.indexOf('.') < 0;
    }

    private static boolean isDisallowedAddress(InetAddress address) {
        if (
            address.isAnyLocalAddress() ||
            address.isLoopbackAddress() ||
            address.isLinkLocalAddress() ||
            address.isSiteLocalAddress() ||
            address.isMulticastAddress()
        ) {
            return true;
        }
        byte[] raw = address.getAddress();
        if (raw.length == 16) {
            int first = raw[0] & 0xff;
            if ((first & 0xfe) == 0xfc) {
                return true;
            }
            boolean ipv4Mapped = true;
            for (int i = 0; i < 10; i++) {
                if (raw[i] != 0) {
                    ipv4Mapped = false;
                    break;
                }
            }
            if (ipv4Mapped && (raw[10] & 0xff) == 0xff && (raw[11] & 0xff) == 0xff) {
                return isDisallowedIpv4(raw, 12);
            }
            return false;
        }
        if (raw.length == 4) {
            return isDisallowedIpv4(raw, 0);
        }
        return false;
    }

    private static boolean isDisallowedIpv4(byte[] raw, int offset) {
        int first = raw[offset] & 0xff;
        int second = raw[offset + 1] & 0xff;
        return (
            first == 0 ||
            first == 10 ||
            first == 127 ||
            (first == 169 && second == 254) ||
            (first == 172 && second >= 16 && second <= 31) ||
            (first == 192 && second == 168) ||
            (first == 100 && second >= 64 && second <= 127) ||
            first >= 224
        );
    }
}
