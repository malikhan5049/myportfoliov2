package com.okta.developer.payments.web.filter;

import java.net.URI;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

public class SpaWebFilter implements WebFilter {

    private final String gatewayUrl;
    private final String applicationName;

    public SpaWebFilter(String gatewayUrl, String applicationName) {
        this.gatewayUrl = gatewayUrl == null ? "" : gatewayUrl.trim();
        this.applicationName = applicationName;
        if (!this.gatewayUrl.isBlank()) {
            validateGatewayUrl(this.gatewayUrl);
        }
    }

    /**
     * Redirects browser document requests to the gateway-hosted application when {@code app.gateway.url} is set.
     * Otherwise, forwards any unmapped paths (except those containing a period) to the client {@code index.html}.
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (
            !path.startsWith("/api") &&
            !path.startsWith("/management") &&
            !path.startsWith("/v3/api-docs") &&
            !path.contains(".") &&
            path.matches("/(.*)")
        ) {
            if (isGatewayRedirectEnabled() && isBrowserDocumentRequest(exchange)) {
                exchange.getResponse().setStatusCode(HttpStatus.FOUND);
                exchange.getResponse().getHeaders().setLocation(URI.create(gatewayTarget()));
                return exchange.getResponse().setComplete();
            }
            return chain.filter(exchange.mutate().request(exchange.getRequest().mutate().path("/index.html").build()).build());
        }
        return chain.filter(exchange);
    }

    /**
     * Validates the configured gateway URL once at construction, so a malformed value fails startup instead of
     * throwing from {@code URI.create} on every redirected browser request.
     */
    private static void validateGatewayUrl(String gatewayUrl) {
        final URI uri;
        try {
            uri = URI.create(gatewayUrl);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid app.gateway.url '" + gatewayUrl + "': not a valid URI", e);
        }
        String scheme = uri.getScheme();
        if (!uri.isAbsolute() || scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
            throw new IllegalArgumentException("Invalid app.gateway.url '" + gatewayUrl + "': must be an absolute http(s) URL");
        }
    }

    private boolean isGatewayRedirectEnabled() {
        return !gatewayUrl.isBlank();
    }

    private boolean isBrowserDocumentRequest(ServerWebExchange exchange) {
        HttpMethod method = exchange.getRequest().getMethod();
        if (method != HttpMethod.GET && method != HttpMethod.HEAD) {
            return false;
        }
        return exchange.getRequest().getHeaders().getAccept().contains(MediaType.TEXT_HTML);
    }

    private String gatewayTarget() {
        String base = gatewayUrl.endsWith("/") ? gatewayUrl.substring(0, gatewayUrl.length() - 1) : gatewayUrl;
        return base + "/" + applicationName;
    }
}
