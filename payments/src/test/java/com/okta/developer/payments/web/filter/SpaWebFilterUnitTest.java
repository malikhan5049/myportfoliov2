package com.okta.developer.payments.web.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

class SpaWebFilterUnitTest {

    private static final String GATEWAY_URL = "http://localhost:8080";

    private final AtomicBoolean chainInvoked = new AtomicBoolean(false);
    private final AtomicReference<String> forwardedPath = new AtomicReference<>();

    private WebFilterChain capturingChain() {
        return exchange -> {
            chainInvoked.set(true);
            forwardedPath.set(exchange.getRequest().getURI().getPath());
            return Mono.empty();
        };
    }

    private MockServerWebExchange htmlGet(String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path).accept(MediaType.TEXT_HTML).build());
    }

    @Test
    void redirectsRootDocumentRequestToGateway() {
        MockServerWebExchange exchange = htmlGet("/");

        new SpaWebFilter(GATEWAY_URL, "payments").filter(exchange, capturingChain()).block();

        assertThat(chainInvoked).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(exchange.getResponse().getHeaders().getLocation()).isEqualTo(URI.create("http://localhost:8080/payments"));
    }

    @Test
    void forwardsToIndexWhenGatewayUrlIsBlank() {
        MockServerWebExchange exchange = htmlGet("/");

        new SpaWebFilter("", "payments").filter(exchange, capturingChain()).block();

        assertThat(chainInvoked).isTrue();
        assertThat(forwardedPath).hasValue("/index.html");
    }

    @Test
    void doesNotRedirectApiRequests() {
        MockServerWebExchange exchange = htmlGet("/api/payments");

        new SpaWebFilter(GATEWAY_URL, "payments").filter(exchange, capturingChain()).block();

        assertThat(chainInvoked).isTrue();
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }

    @Test
    void doesNotRedirectStaticAssets() {
        MockServerWebExchange exchange = htmlGet("/remoteEntry.js");

        new SpaWebFilter(GATEWAY_URL, "payments").filter(exchange, capturingChain()).block();

        assertThat(chainInvoked).isTrue();
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }

    @Test
    void redirectsHeadDocumentRequestToGateway() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.head("/").accept(MediaType.TEXT_HTML).build());

        new SpaWebFilter(GATEWAY_URL, "payments").filter(exchange, capturingChain()).block();

        assertThat(chainInvoked).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(exchange.getResponse().getHeaders().getLocation()).isEqualTo(URI.create("http://localhost:8080/payments"));
    }

    @Test
    void doesNotRedirectJsonRequestsOnDocumentPaths() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
            MockServerHttpRequest.get("/payments/payment/5").accept(MediaType.APPLICATION_JSON).build()
        );

        new SpaWebFilter(GATEWAY_URL, "payments").filter(exchange, capturingChain()).block();

        assertThat(chainInvoked).isTrue();
        assertThat(forwardedPath).hasValue("/index.html");
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }

    @Test
    void rejectsMalformedGatewayUrl() {
        assertThatThrownBy(() -> new SpaWebFilter("localhost:8080", "payments"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("app.gateway.url");
    }
}
