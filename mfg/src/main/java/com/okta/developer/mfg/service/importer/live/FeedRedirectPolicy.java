package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.service.importer.SourceUrlPolicy;
import java.net.URI;
import java.util.Locale;
import java.util.Set;

/**
 * Redirect policy for live offer feeds: only absolute http/https targets without credentials on public hosts are
 * followed; loops and private/loopback/link-local targets are rejected unless explicitly allowlisted.
 */
public final class FeedRedirectPolicy {

    /** Maximum number of redirect hops followed per fetch; the caller counts hops. */
    public static final int MAX_HOPS = 3;

    public record Next(URI target) {}

    private FeedRedirectPolicy() {}

    /**
     * Resolves the {@code Location} header of a redirect response against the current URI and validates it.
     *
     * @throws IllegalArgumentException when the Location header is missing/invalid, the scheme is not http/https,
     *         the target carries credentials, it loops back to a visited URI, or it is a private/unsafe address
     */
    public static Next next(URI current, String locationHeader, Set<URI> visited, boolean allowPrivateTargets) {
        if (current == null) {
            throw new IllegalArgumentException("current feed URI is required");
        }
        if (locationHeader == null || locationHeader.isBlank()) {
            throw new IllegalArgumentException("redirect Location header is missing");
        }
        URI location;
        try {
            location = URI.create(locationHeader.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("redirect Location header is invalid: " + locationHeader.trim(), e);
        }
        URI target = current.resolve(location);
        String scheme = target.getScheme() == null ? "" : target.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IllegalArgumentException("redirect target uses an unsupported scheme: " + scheme);
        }
        if (target.getUserInfo() != null) {
            throw new IllegalArgumentException("redirect target must not contain credentials");
        }
        if (visited != null && visited.contains(target)) {
            throw new IllegalArgumentException("redirect loop detected for " + sanitize(target));
        }
        if (!SourceUrlPolicy.isSafeRedirectUri(target, allowPrivateTargets)) {
            throw new IllegalArgumentException("redirect target is a private or unsafe address: " + sanitize(target));
        }
        return new Next(target);
    }

    /** Renders a URI as {@code scheme://host/path} with query, fragment and user-info stripped, for safe logging. */
    static String sanitize(URI uri) {
        if (uri == null) {
            return "";
        }
        StringBuilder rendered = new StringBuilder();
        if (uri.getScheme() != null) {
            rendered.append(uri.getScheme().toLowerCase(Locale.ROOT)).append("://");
        }
        if (uri.getHost() != null) {
            rendered.append(uri.getHost());
        }
        String path = uri.getPath();
        if (path != null && !path.isEmpty()) {
            rendered.append(path);
        }
        return rendered.toString();
    }
}
