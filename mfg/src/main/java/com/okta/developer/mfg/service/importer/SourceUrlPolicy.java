package com.okta.developer.mfg.service.importer;

import java.net.URI;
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
}
