package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.OfferDetail;
import com.okta.developer.mfg.service.affiliate.AffiliateRedirectService;
import com.okta.developer.mfg.service.browse.PublicCatalogueService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Public read-only offer detail. Anonymous GET is permitted by {@code SecurityConfiguration.PUBLIC_GET_PATTERNS};
 * an offer that is not servable (missing, BACKGROUND, WITHDRAWN or outside its window) is a 404.
 *
 * <p>Optional {@code lat}, {@code lon} and {@code radius} supply matching context. Coordinates must be finite, inside
 * the globe and supplied together; a missing half, an out-of-range coordinate or a negative radius is a 400. The
 * radius defaults to 10 km and is clamped into 1-50 km. Without coordinates - or while nearby business matching is
 * disabled - the detail still carries the matching metadata ({@code brandKey}) but no match outcome.
 */
@RestController
@RequestMapping("/api/public/offers")
public class OfferDetailResource {

    private static final int DEFAULT_RADIUS_METRES = 10_000;
    private static final int MIN_RADIUS_METRES = 1_000;
    private static final int MAX_RADIUS_METRES = 50_000;

    private final PublicCatalogueService catalogue;
    private final AffiliateRedirectService redirects;

    public OfferDetailResource(PublicCatalogueService catalogue, AffiliateRedirectService redirects) {
        this.catalogue = catalogue;
        this.redirects = redirects;
    }

    @GetMapping("/{id}")
    public Mono<OfferDetail> get(
        @PathVariable("id") Long id,
        @RequestParam(name = "lat", required = false) Double lat,
        @RequestParam(name = "lon", required = false) Double lon,
        @RequestParam(name = "radius", required = false, defaultValue = "" + DEFAULT_RADIUS_METRES) int radius
    ) {
        if ((lat == null) != (lon == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lat and lon must be supplied together");
        }
        if (lat != null && lon != null) {
            if (!Double.isFinite(lat) || lat < -90.0 || lat > 90.0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lat out of range");
            }
            if (!Double.isFinite(lon) || lon < -180.0 || lon > 180.0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lon out of range");
            }
        }
        if (radius < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "radius must not be negative");
        }
        int clampedRadius = clamp(radius, MIN_RADIUS_METRES, MAX_RADIUS_METRES);
        return catalogue
            .offerDetail(id, lat, lon, lat == null ? null : clampedRadius)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found")));
    }

    @GetMapping("/{id}/out")
    public Mono<ResponseEntity<Void>> out(
        @PathVariable("id") Long id,
        @RequestHeader(name = "X-Anonymous-Id", required = false) String anonymousId,
        @RequestHeader(name = "User-Agent", required = false) String userAgent,
        ServerHttpRequest request
    ) {
        String clientIp = null;
        if (request.getRemoteAddress() != null && request.getRemoteAddress().getAddress() != null) {
            clientIp = request.getRemoteAddress().getAddress().getHostAddress();
        }
        return redirects.redirect(id, anonymousId, userAgent, clientIp);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
