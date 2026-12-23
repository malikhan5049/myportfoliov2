package com.okta.developer.mfg.web.filter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.okta.developer.mfg.config.PublicRateLimitProperties;
import com.okta.developer.mfg.config.SecurityConfiguration;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Hard per-IP token-bucket rate limiting for the allowlisted public GET surface
 * ({@link SecurityConfiguration#isPublicGet(ServerWebExchange)}) plus anonymous identity issuance
 * ({@link SecurityConfiguration#isAnonymousIdentityIssuance(ServerWebExchange)}). Other requests pass through without
 * touching a bucket, so security 401/403 still wins there. This runs after Spring Security ({@code -100}) and before
 * controller dispatch.
 */
@Component
public class PublicRateLimitFilter implements WebFilter, Ordered {

    /**
     * Order after the Spring Security filter chain (-100) so authentication/authorization errors are produced by
     * security, and well before handler dispatch.
     */
    public static final int FILTER_ORDER = -50;

    private static final MediaType PROBLEM_JSON = MediaType.parseMediaType("application/problem+json");

    private final PublicRateLimitProperties properties;
    private final ClientIpResolver clientIpResolver;
    private final Clock clock;
    private final Cache<String, TokenBucket> buckets;

    @Autowired
    public PublicRateLimitFilter(PublicRateLimitProperties properties) {
        this(properties, new ClientIpResolver(properties.trustedProxies()), Clock.systemUTC());
    }

    public PublicRateLimitFilter(PublicRateLimitProperties properties, ClientIpResolver clientIpResolver, Clock clock) {
        this.properties = properties;
        this.clientIpResolver = clientIpResolver;
        this.clock = clock;
        this.buckets = Caffeine
            .newBuilder()
            .maximumSize(properties.maxBuckets())
            .expireAfterAccess(properties.idleExpiry())
            .build();
    }

    @Override
    public int getOrder() {
        return FILTER_ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (
            !properties.enabled() ||
            !(SecurityConfiguration.isPublicGet(exchange) || SecurityConfiguration.isAnonymousIdentityIssuance(exchange))
        ) {
            return chain.filter(exchange);
        }

        String clientIp = clientIpResolver.resolve(exchange.getRequest());
        TokenBucket bucket = buckets.get(clientIp, key -> new TokenBucket(properties.capacity(), properties.refillPerSecond()));
        TokenBucket.Decision decision = bucket.consume(clock.instant());

        ServerHttpResponse response = exchange.getResponse();
        HttpHeaders headers = response.getHeaders();
        headers.set("RateLimit-Limit", Long.toString(decision.limit()));
        headers.set("RateLimit-Remaining", Long.toString(decision.remaining()));
        headers.set("RateLimit-Reset", Long.toString(decision.resetSeconds()));

        if (decision.allowed()) {
            return chain.filter(exchange);
        }

        long retryAfter = Math.max(1L, decision.retryAfterSeconds());
        headers.set("Retry-After", Long.toString(retryAfter));
        headers.setContentType(PROBLEM_JSON);
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);

        String instance = exchange.getRequest().getPath().value();
        String detail = "Rate limit exceeded for the public API. Retry after " + retryAfter + " seconds.";
        String body =
            "{\"type\":\"about:blank\",\"title\":\"Too Many Requests\",\"status\":429,\"detail\":\"" +
            escapeJson(detail) +
            "\",\"instance\":\"" +
            escapeJson(instance) +
            "\"}";

        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    private static String escapeJson(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
