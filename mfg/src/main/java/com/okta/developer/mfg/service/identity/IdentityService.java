package com.okta.developer.mfg.service.identity;

import com.okta.developer.mfg.config.IdentityProperties;
import com.okta.developer.mfg.repository.IdentityRepository;
import com.okta.developer.mfg.security.SecurityUtils;
import java.util.Optional;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Resolves the {@code userKey} for a request: the JWT {@code sub} claim for signed-in users, otherwise
 * {@code anon:<token>} from an ACTIVE {@code mfg_anon} cookie. A missing, forged or tombstoned anonymous cookie on a
 * write is a 401.
 */
@Service
public class IdentityService {

    public static final String STATUS_ACTIVE = "ACTIVE";

    private final IdentityProperties properties;
    private final IdentityRepository identityRepository;

    public IdentityService(IdentityProperties properties, IdentityRepository identityRepository) {
        this.properties = properties;
        this.identityRepository = identityRepository;
    }

    public Mono<String> resolveUserKey(ServerWebExchange exchange) {
        return SecurityUtils.getCurrentUserSubject().switchIfEmpty(Mono.defer(() -> resolveAnonymous(exchange)));
    }

    public Mono<String> requireAuthenticatedSubject() {
        return SecurityUtils
            .getCurrentUserSubject()
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required")));
    }

    public Optional<String> anonymousToken(ServerWebExchange exchange) {
        HttpCookie cookie = exchange.getRequest().getCookies().getFirst(properties.anonCookieName());
        if (cookie == null || cookie.getValue() == null || cookie.getValue().isBlank()) {
            return Optional.empty();
        }
        return Optional.of(cookie.getValue());
    }

    private Mono<String> resolveAnonymous(ServerWebExchange exchange) {
        Optional<String> token = anonymousToken(exchange);
        if (token.isEmpty()) {
            return Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Anonymous identity required"));
        }
        String raw = token.get();
        return identityRepository
            .findByHash(IdentityKeys.hashToken(raw))
            .flatMap(state -> {
                if (STATUS_ACTIVE.equals(state.status()) && state.tombstonedAt() == null) {
                    return Mono.just(IdentityKeys.anonUserKey(raw));
                }
                return Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Anonymous identity is not active"));
            })
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Anonymous identity required")));
    }
}