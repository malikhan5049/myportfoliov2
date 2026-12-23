package com.okta.developer.mfg.service.identity;

import com.okta.developer.mfg.config.IdentityProperties;
import com.okta.developer.mfg.repository.IdentityRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.http.HttpCookie;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Issues reusable anonymous identity keys. A request carrying an ACTIVE {@code mfg_anon} cookie gets that same key
 * back (its {@code last_seen_at} touched); any other request gets a fresh key whose hash is persisted and whose raw
 * token is returned only in the HttpOnly cookie.
 */
@Service
public class AnonymousIdentityService {

    public record AnonymousKeyResponse(String userKey) {}

    private final IdentityProperties properties;
    private final IdentityRepository identityRepository;

    public AnonymousIdentityService(IdentityProperties properties, IdentityRepository identityRepository) {
        this.properties = properties;
        this.identityRepository = identityRepository;
    }

    public Mono<AnonymousKeyResponse> issueOrReuse(ServerWebExchange exchange) {
        Instant now = Instant.now();
        Optional<String> existing = readCookie(exchange);
        if (existing.isPresent()) {
            String token = existing.get();
            String hash = IdentityKeys.hashToken(token);
            return identityRepository
                .findByHash(hash)
                .filter(state -> IdentityService.STATUS_ACTIVE.equals(state.status()) && state.tombstonedAt() == null)
                .flatMap(state -> identityRepository.touch(hash, now).thenReturn(token))
                .map(reused -> {
                    writeCookie(exchange, reused);
                    return new AnonymousKeyResponse(IdentityKeys.anonUserKey(reused));
                })
                .switchIfEmpty(Mono.defer(() -> issueNew(exchange, now)));
        }
        return issueNew(exchange, now);
    }

    private Mono<AnonymousKeyResponse> issueNew(ServerWebExchange exchange, Instant now) {
        String token = IdentityKeys.generateToken(properties.anonKeyBytes());
        String hash = IdentityKeys.hashToken(token);
        return identityRepository.insert(hash, now).then(Mono.fromSupplier(() -> {
            writeCookie(exchange, token);
            return new AnonymousKeyResponse(IdentityKeys.anonUserKey(token));
        }));
    }

    private Optional<String> readCookie(ServerWebExchange exchange) {
        HttpCookie cookie = exchange.getRequest().getCookies().getFirst(properties.anonCookieName());
        if (cookie == null || cookie.getValue() == null || cookie.getValue().isBlank()) {
            return Optional.empty();
        }
        return Optional.of(cookie.getValue());
    }

    private void writeCookie(ServerWebExchange exchange, String token) {
        ResponseCookie cookie = ResponseCookie
            .from(properties.anonCookieName(), token)
            .httpOnly(true)
            .sameSite("Lax")
            .path("/")
            .maxAge(properties.anonCookieMaxAge())
            .secure(properties.anonCookieSecure())
            .build();
        exchange.getResponse().addCookie(cookie);
    }
}