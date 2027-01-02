package com.okta.developer.mfg.service.affiliate;

import com.okta.developer.mfg.config.AffiliateProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.AffiliateClickRepository;
import com.okta.developer.mfg.repository.OfferDetailRepository;
import com.okta.developer.mfg.repository.OfferRedirectTarget;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

/**
 * Resolves the public outbound click for a servable offer: validates the destination (absolute http/https, no
 * credentials, no control characters, no DNS lookup), composes an affiliate-tracked URL only when the global toggle
 * and the offer's programme configuration are enabled, records an anonymised click best-effort and returns a
 * 302 redirect with {@code Cache-Control: no-store}.
 */
@Service
public class AffiliateRedirectService {

    private static final Logger LOG = LoggerFactory.getLogger(AffiliateRedirectService.class);
    private static final int MAX_CLIENT_ID_LENGTH = 128;

    private final OfferDetailRepository offers;
    private final AffiliateClickRepository clicks;
    private final AffiliateProperties properties;
    private final OfferLifecycleProperties lifecycleProperties;
    private final Clock clock;

    public AffiliateRedirectService(
        OfferDetailRepository offers,
        AffiliateClickRepository clicks,
        AffiliateProperties properties,
        OfferLifecycleProperties lifecycleProperties,
        Clock clock
    ) {
        this.offers = offers;
        this.clicks = clicks;
        this.properties = properties;
        this.lifecycleProperties = lifecycleProperties;
        this.clock = clock;
    }

    public Mono<ResponseEntity<Void>> redirect(long offerId, String anonymousId, String userAgent, String clientIp) {
        return redirect(offerId, anonymousId, userAgent, clientIp, clock.instant());
    }

    /** Package-visible deterministic entrypoint used by unit tests that pin the click instant. */
    public Mono<ResponseEntity<Void>> redirect(
        long offerId,
        String anonymousId,
        String userAgent,
        String clientIp,
        Instant now
    ) {
        return offers
            .findRedirectTargetById(offerId, lifecycleProperties.freshnessTtlDays())
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found")))
            .flatMap(target -> {
                String destination = resolveDestination(target);
                URI destinationUri = validateUrl(destination);
                if (destinationUri == null) {
                    return Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer destination unavailable"));
                }
                AffiliateProperties.ProgramConfig config = matchingProgram(target.affiliateProgram()).orElse(null);
                String resolvedDestination = composeTrackedUrl(target, destinationUri.toString(), config);
                URI finalUri = validateUrl(resolvedDestination);
                String finalUrl = finalUri == null ? destinationUri.toString() : finalUri.toString();

                String merchant = firstNonBlank(target.affiliateMerchant(), config == null ? null : config.getMerchant());
                String program = firstNonBlank(target.affiliateProgram(), config == null ? null : config.getProgram());
                String clientId = safeClientId(anonymousId) ? anonymousId.trim() : clientIp;
                String sessionHash = sessionHash(clientId, userAgent, now, properties.getClickSalt());

                return clicks
                    .record(target.id(), target.offerKey(), merchant, program, sessionHash, now)
                    .onErrorResume(error -> {
                        LOG.warn("Failed to record affiliate click for offer {}", target.id(), error);
                        return Mono.empty();
                    })
                    .thenReturn(
                        ResponseEntity.status(HttpStatus.FOUND)
                            .location(URI.create(finalUrl))
                            .header(HttpHeaders.CACHE_CONTROL, "no-store")
                            .build()
                    );
            });
    }

    static String resolveDestination(OfferRedirectTarget target) {
        if (target.affiliateDestinationUrl() != null && !target.affiliateDestinationUrl().isBlank()) {
            return target.affiliateDestinationUrl().trim();
        }
        if (target.deepLink() != null && !target.deepLink().isBlank() && validateUrl(target.deepLink().trim()) != null) {
            return target.deepLink().trim();
        }
        return target.sourceUrl() == null ? null : target.sourceUrl().trim();
    }

    private String composeTrackedUrl(OfferRedirectTarget target, String destination, AffiliateProperties.ProgramConfig config) {
        if (!properties.isEnabled() || config == null || !config.isEnabled()) {
            return destination;
        }
        String template = config.getTrackedUrlTemplate();
        String tag = config.getTag();
        if (template != null && !template.isBlank()) {
            if (!template.contains("{url}")) {
                return destination;
            }
            String tracked = template
                .replace("{url}", encode(destination))
                .replace("{tag}", encode(tag == null ? "" : tag))
                .replace("{offerId}", String.valueOf(target.id()));
            return validateUrl(tracked) == null ? destination : tracked;
        }
        if (tag != null && !tag.isBlank()) {
            String tagParam = config.getTagParam() == null || config.getTagParam().isBlank() ? "tag" : config.getTagParam();
            String tracked;
            try {
                tracked = UriComponentsBuilder.fromUriString(destination)
                    .replaceQueryParam(tagParam, tag)
                    .build()
                    .toUriString();
            } catch (RuntimeException e) {
                return destination;
            }
            return validateUrl(tracked) == null ? destination : tracked;
        }
        return destination;
    }

    private Optional<AffiliateProperties.ProgramConfig> matchingProgram(String affiliateProgram) {
        if (affiliateProgram == null || affiliateProgram.isBlank()) {
            return Optional.empty();
        }
        String wanted = affiliateProgram.trim().toLowerCase(Locale.ROOT);
        for (Map.Entry<String, AffiliateProperties.ProgramConfig> entry : properties.getPrograms().entrySet()) {
            AffiliateProperties.ProgramConfig config = entry.getValue();
            if (config == null) {
                continue;
            }
            if (keyMatches(entry.getKey(), wanted) || keyMatches(config.getProgram(), wanted)) {
                return Optional.of(config);
            }
        }
        return Optional.empty();
    }

    private static boolean keyMatches(String candidate, String wanted) {
        return candidate != null && candidate.trim().toLowerCase(Locale.ROOT).equals(wanted);
    }

    /**
     * Lightweight outbound URL policy: absolute http/https, non-blank host, no user info and no control characters.
     * Deliberately performs no DNS lookup or address classification because this is a browser redirect target.
     */
    static URI validateUrl(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 || c == 0x7f) {
                return null;
            }
        }
        URI uri;
        try {
            uri = URI.create(value.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            return null;
        }
        String normalizedScheme = scheme.toLowerCase(Locale.ROOT);
        if (!normalizedScheme.equals("http") && !normalizedScheme.equals("https")) {
            return null;
        }
        if (uri.getUserInfo() != null) {
            return null;
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return null;
        }
        return uri;
    }

    static String sessionHash(String clientId, String userAgent, Instant clickedAt, String salt) {
        String date = DateTimeFormatter.ISO_LOCAL_DATE.format(clickedAt.atOffset(ZoneOffset.UTC).toLocalDate());
        String material =
            nullToEmpty(clientId) + "|" + nullToEmpty(userAgent) + "|" + date + "|" + nullToEmpty(salt);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(material.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    private static boolean safeClientId(String value) {
        if (value == null) {
            return false;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_CLIENT_ID_LENGTH) {
            return false;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < 0x20 || c == 0x7f) {
                return false;
            }
        }
        return true;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String firstNonBlank(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) {
            return primary;
        }
        return fallback;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
