package com.okta.developer.mfg.web.filter;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;

class ClientIpResolverTest {

    private static ServerHttpRequest request(String remote, String... forwardedFor) throws Exception {
        MockServerHttpRequest.BaseBuilder<?> builder = MockServerHttpRequest
            .get("/api/offers/nearby")
            .remoteAddress(new InetSocketAddress(InetAddress.getByName(remote), 54321));
        for (String value : forwardedFor) {
            builder = builder.header("X-Forwarded-For", value);
        }
        return builder.build();
    }

    @Test
    void ignoresForwardedHeaderWhenNoTrustedProxiesConfigured() throws Exception {
        ClientIpResolver resolver = new ClientIpResolver(List.of());
        assertThat(resolver.resolve(request("10.0.0.5", "203.0.113.7"))).isEqualTo("10.0.0.5");
    }

    @Test
    void usesFirstHopWhenRemoteIsTrustedCidr() throws Exception {
        ClientIpResolver resolver = new ClientIpResolver(List.of("10.0.0.0/24"));
        assertThat(resolver.resolve(request("10.0.0.5", "203.0.113.7"))).isEqualTo("203.0.113.7");
    }

    @Test
    void usesFirstHopOfCommaSeparatedList() throws Exception {
        ClientIpResolver resolver = new ClientIpResolver(List.of("10.0.0.0/24"));
        assertThat(resolver.resolve(request("10.0.0.5", "203.0.113.7, 10.0.0.5"))).isEqualTo("203.0.113.7");
    }

    @Test
    void fallsBackToRemoteForMalformedOrBlankHeader() throws Exception {
        ClientIpResolver resolver = new ClientIpResolver(List.of("10.0.0.0/24"));
        assertThat(resolver.resolve(request("10.0.0.5", "not-an-ip"))).isEqualTo("10.0.0.5");
        assertThat(resolver.resolve(request("10.0.0.5", "   "))).isEqualTo("10.0.0.5");
        assertThat(resolver.resolve(request("10.0.0.5", ""))).isEqualTo("10.0.0.5");
        assertThat(resolver.resolve(request("10.0.0.5"))).isEqualTo("10.0.0.5");
    }

    @Test
    void matchesTrustedIpv6Cidr() throws Exception {
        ClientIpResolver resolver = new ClientIpResolver(List.of("2001:db8::/32"));
        assertThat(resolver.resolve(request("2001:db8::1", "198.51.100.9"))).isEqualTo("198.51.100.9");
    }

    @Test
    void ignoresSpoofedHeaderFromUntrustedPeer() throws Exception {
        ClientIpResolver resolver = new ClientIpResolver(List.of("10.0.0.0/24"));
        assertThat(resolver.resolve(request("198.51.100.20", "203.0.113.7"))).isEqualTo("198.51.100.20");
    }

    @Test
    void matchesExactTrustedAddress() throws Exception {
        ClientIpResolver resolver = new ClientIpResolver(List.of("10.0.0.5"));
        assertThat(resolver.resolve(request("10.0.0.5", "203.0.113.7"))).isEqualTo("203.0.113.7");
        assertThat(resolver.resolve(request("10.0.0.6", "203.0.113.7"))).isEqualTo("10.0.0.6");
    }
}
