package com.okta.developer.mfg.service.importer.live;

import io.netty.channel.ChannelOption;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

/**
 * WebClient/Reactor Netty implementation of {@link FeedHttpClient}: project User-Agent, 3s connect timeout,
 * coded buffer limit of 6 MiB plus an explicit byte check against the per-source cap.
 */
@Service
public class WebFeedClient implements FeedHttpClient {

    public static final String DEFAULT_USER_AGENT = "mfg-offer-fetcher/1.0 (+https://myportfoliov2.local)";
    public static final int MAX_BUFFER_BYTES = 6 * 1024 * 1024;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final byte[] EMPTY_BODY = new byte[0];

    private final WebClient webClient;

    public WebFeedClient(WebClient.Builder webClientBuilder) {
        HttpClient httpClient = HttpClient.create().option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) CONNECT_TIMEOUT.toMillis());
        this.webClient = webClientBuilder
            .clone()
            .clientConnector(new ReactorClientHttpConnector(httpClient))
            .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(MAX_BUFFER_BYTES))
            .build();
    }

    @Override
    public Mono<String> getText(String url, Duration timeout, int maxBytes) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            return Mono.error(new IllegalArgumentException("timeout must be positive"));
        }
        if (maxBytes < 1 || maxBytes > MAX_BUFFER_BYTES) {
            return Mono.error(new IllegalArgumentException("maxBytes must be between 1 and " + MAX_BUFFER_BYTES));
        }
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            return Mono.error(e);
        }
        return webClient
            .get()
            .uri(uri)
            .header(HttpHeaders.USER_AGENT, DEFAULT_USER_AGENT)
            .exchangeToMono(response -> {
                if (response.statusCode().is2xxSuccessful()) {
                    return response.bodyToMono(byte[].class).defaultIfEmpty(EMPTY_BODY);
                }
                int statusCode = response.statusCode().value();
                return response.releaseBody().then(Mono.error(new FeedHttpException(statusCode, url)));
            })
            .map(body -> {
                if (body.length > maxBytes) {
                    throw new FeedPayloadTooLargeException(url, body.length, maxBytes);
                }
                return new String(body, StandardCharsets.UTF_8);
            })
            .timeout(timeout);
    }

    public static class FeedHttpException extends RuntimeException {

        private final int statusCode;

        public FeedHttpException(int statusCode, String url) {
            super("Feed request to " + url + " returned HTTP " + statusCode);
            this.statusCode = statusCode;
        }

        public int statusCode() {
            return statusCode;
        }
    }

    public static class FeedPayloadTooLargeException extends RuntimeException {

        private final int actualBytes;
        private final int maxBytes;

        public FeedPayloadTooLargeException(String url, int actualBytes, int maxBytes) {
            super("Feed response from " + url + " exceeded size limit: " + actualBytes + " bytes > " + maxBytes + " bytes");
            this.actualBytes = actualBytes;
            this.maxBytes = maxBytes;
        }

        public int actualBytes() {
            return actualBytes;
        }

        public int maxBytes() {
            return maxBytes;
        }
    }
}
