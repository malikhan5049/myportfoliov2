package com.okta.developer.mfg.web.filter;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.server.reactive.ServerHttpRequest;

/**
 * Resolves the client IP used as the rate-limit bucket key. The {@code X-Forwarded-For} header is honoured only when
 * the immediate peer address matches a configured trusted proxy (exact address or CIDR); then only the first hop is
 * taken. Malformed or blank headers and untrusted peers fall back to the remote address.
 */
public final class ClientIpResolver {

    private static final String UNKNOWN = "unknown";

    private final List<Prefix> trustedProxies;

    public ClientIpResolver(List<String> trustedProxies) {
        List<Prefix> prefixes = new ArrayList<>();
        if (trustedProxies != null) {
            for (String entry : trustedProxies) {
                if (entry != null && !entry.isBlank()) {
                    prefixes.add(Prefix.parse(entry.trim()));
                }
            }
        }
        this.trustedProxies = List.copyOf(prefixes);
    }

    public String resolve(ServerHttpRequest request) {
        InetSocketAddress remote = request.getRemoteAddress();
        InetAddress remoteAddress = remote != null ? remote.getAddress() : null;
        String remoteIp = remoteAddress != null ? hostAddress(remoteAddress) : UNKNOWN;

        if (remoteAddress == null || !isTrusted(remoteAddress)) {
            return remoteIp;
        }

        String header = request.getHeaders().getFirst("X-Forwarded-For");
        if (header == null || header.isBlank()) {
            return remoteIp;
        }
        String firstHop = header.split(",")[0].trim();
        if (!isValidIpLiteral(firstHop)) {
            return remoteIp;
        }
        InetAddress forwarded = parseLiteral(firstHop);
        return forwarded != null ? hostAddress(forwarded) : remoteIp;
    }

    private boolean isTrusted(InetAddress address) {
        byte[] bytes = address.getAddress();
        for (Prefix prefix : trustedProxies) {
            if (prefix.matches(bytes)) {
                return true;
            }
        }
        return false;
    }

    private static String hostAddress(InetAddress address) {
        String host = address.getHostAddress();
        int scope = host.indexOf('%');
        return scope >= 0 ? host.substring(0, scope) : host;
    }

    private static boolean isValidIpLiteral(String value) {
        return parseLiteral(value) != null;
    }

    private static InetAddress parseLiteral(String value) {
        if (value == null) {
            return null;
        }
        String candidate = value.trim();
        if (candidate.isEmpty()) {
            return null;
        }
        if (isIpv4Literal(candidate) || isIpv6Literal(candidate)) {
            try {
                // A validated literal never triggers DNS resolution.
                return InetAddress.getByName(candidate);
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    private static boolean isIpv4Literal(String value) {
        String[] parts = value.split("\\.", -1);
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3) {
                return false;
            }
            for (int i = 0; i < part.length(); i++) {
                if (!Character.isDigit(part.charAt(i))) {
                    return false;
                }
            }
            if (Integer.parseInt(part) > 255) {
                return false;
            }
        }
        return true;
    }

    private static boolean isIpv6Literal(String value) {
        if (!value.contains(":")) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!hex && c != ':' && c != '.') {
                return false;
            }
        }
        return true;
    }

    private record Prefix(byte[] network, int prefixBits, int familyLength) {

        static Prefix parse(String entry) {
            String addressPart = entry;
            int prefixBits = -1;
            int slash = entry.indexOf('/');
            if (slash >= 0) {
                addressPart = entry.substring(0, slash).trim();
                String bits = entry.substring(slash + 1).trim();
                try {
                    prefixBits = Integer.parseInt(bits);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Invalid trusted proxy prefix: " + entry, e);
                }
            }
            InetAddress address = parseLiteral(addressPart);
            if (address == null) {
                throw new IllegalArgumentException("Invalid trusted proxy address: " + entry);
            }
            byte[] bytes = address.getAddress();
            int familyLength = bytes.length * 8;
            if (prefixBits < 0) {
                prefixBits = familyLength;
            }
            if (prefixBits > familyLength) {
                throw new IllegalArgumentException("Trusted proxy prefix length out of range: " + entry);
            }
            return new Prefix(bytes, prefixBits, familyLength);
        }

        boolean matches(byte[] candidate) {
            if (candidate.length * 8 != familyLength) {
                return false;
            }
            int fullBytes = prefixBits / 8;
            for (int i = 0; i < fullBytes; i++) {
                if (candidate[i] != network[i]) {
                    return false;
                }
            }
            int remainingBits = prefixBits % 8;
            if (remainingBits == 0) {
                return true;
            }
            int mask = (0xFF << (8 - remainingBits)) & 0xFF;
            return (candidate[fullBytes] & mask) == (network[fullBytes] & mask);
        }
    }
}
