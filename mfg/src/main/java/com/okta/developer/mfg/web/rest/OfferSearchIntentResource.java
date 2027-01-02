package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.search.intent.OfferSearchIntentResponse;
import com.okta.developer.mfg.service.search.intent.OfferSearchIntentService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Public natural-language offer search endpoint.
 *
 * <p>Example:
 * <pre>
 * curl 'http://localhost:8085/api/public/offers/search-intent?q=coffee%20under%2050%20in%20Riyadh'
 * </pre>
 *
 * <p>The query is parsed deterministically (English and basic Arabic) into categories, keywords, budget, location
 * (Saudi city names or explicit coordinates) and radius; an optional model hook can refine the intent when
 * {@code mfg.intent.model-hook-enabled=true}. Explicit {@code lat}/{@code lon}/{@code radius} context is used only
 * when the phrase itself does not supply a location or radius. A missing location (neither parsed nor supplied) is a
 * 400 {@code location_required}.
 *
 * <p>Voice/speech-to-text integration point: a client transcribes speech locally (or via its own STT provider) and
 * passes the transcribed text as {@code q}; speech-to-text is intentionally out of scope for this endpoint.
 */
@RestController
@RequestMapping("/api/public/offers")
public class OfferSearchIntentResource {

    private final OfferSearchIntentService searchIntentService;

    public OfferSearchIntentResource(OfferSearchIntentService searchIntentService) {
        this.searchIntentService = searchIntentService;
    }

    @GetMapping("/search-intent")
    public Mono<OfferSearchIntentResponse> searchIntent(
        @RequestParam(name = "q", required = false) String q,
        @RequestParam(name = "lat", required = false) Double lat,
        @RequestParam(name = "lon", required = false) Double lon,
        @RequestParam(name = "radius", required = false) Integer radius,
        @RequestParam(name = "limit", required = false, defaultValue = "20") int limit,
        @RequestParam(name = "offset", required = false, defaultValue = "0") int offset,
        @RequestParam(name = "countryCode", required = false) String countryCode
    ) {
        if (q == null || q.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "query_required");
        }
        if (lat != null && (lat.isNaN() || lat.isInfinite() || lat < -90.0 || lat > 90.0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lat out of range");
        }
        if (lon != null && (lon.isNaN() || lon.isInfinite() || lon < -180.0 || lon > 180.0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lon out of range");
        }
        return searchIntentService.search(q, lat, lon, radius, limit, offset, countryCode);
    }
}
