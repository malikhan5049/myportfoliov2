package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.netty.channel.ChannelOption;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

/**
 * WebClient/Reactor Netty implementation of {@link FeedHttpClient}: project User-Agent, 3s connect timeout,
 * coded buffer limit of 6 MiB plus a per-source byte cap enforced while reading - an oversized {@code Content-Length}
 * is rejected before reading the body and a streamed body is aborted as soon as the accumulated bytes exceed the cap,
 * releasing every buffer. Redirects are followed by a manual loop guarded by {@link FeedRedirectPolicy} (no automatic
 * following), with a metric per followed hop, and each logical fetch records its duration tagged by source.
 */
@Service
public class WebFeedClient implements FeedHttpClient {

    private static final Logger LOG = LoggerFactory.getLogger(WebFeedClient.class);

    public static final String DEFAULT_USER_AGENT = "mfg-offer-fetcher/1.0 (+https://myportfoliov2.local)";
    public static final int MAX_BUFFER_BYTES = 6 * 1024 * 1024;
    public static final String REDIRECT_METRIC = "mfg.feed.redirects";
    public static final String FETCH_DURATION_METRIC = "mfg.feed.fetch.duration";
    public static final String UNKNOWN_SOURCE_ID = "UNKNOWN";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Set<Integer> REDIRECT_STATUSES = Set.of(301, 302, 303, 307, 308);

    private final WebClient webClient;
    private final MeterRegistry registry;
    private final boolean allowPrivateRedirectTargets;

    @Autowired
    public WebFeedClient(WebClient.Builder webClientBuilder, MeterRegistry registry, OfferSourcesProperties properties) {
        this(webClientBuilder, registry, properties != null && properties.isAllowPrivateRedirectTargets());
    }

    public WebFeedClient(WebClient.Builder webClientBuilder, MeterRegistry registry, boolean allowPrivateRedirectTargets) {
        this.webClient = buildClient(webClientBuilder);
        this.registry = registry == null ? new SimpleMeterRegistry() : registry;
        this.allowPrivateRedirectTargets = allowPrivateRedirectTargets;
    }

    public WebFeedClient(WebClient.Builder webClientBuilder, boolean allowPrivateRedirectTargets) {
        this(webClientBuilder, new SimpleMeterRegistry(), allowPrivateRedirectTargets);
    }

    public WebFeedClient(WebClient.Builder webClientBuilder) {
        this(webClientBuilder, new SimpleMeterRegistry(), false);
    }

    private static WebClient buildClient(WebClient.Builder builder) {
        HttpClient httpClient = HttpClient.create()
            .followRedirect(false)
            .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) CONNECT_TIMEOUT.toMillis());
        return builder
            .clone()
            .clientConnector(new ReactorClientHttpConnector(httpClient))
            .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(MAX_BUFFER_BYTES))
            .build();
    }

    @Override
    public Mono<String> getText(String url, Duration timeout, int maxBytes) {
        return getText(UNKNOWN_SOURCE_ID, url, timeout, maxBytes);
    }

    @Override
    public Mono<String> getText(String sourceId, String url, Duration timeout, int maxBytes) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            return Mono.error(new IllegalArgumentException("timeout must be positive"));
        }
        if (maxBytes < 1 || maxBytes > MAX_BUFFER_BYTES) {
            return Mono.error(new IllegalArgumentException("maxBytes must be between 1 and " + MAX_BUFFER_BYTES));
        }
        URI start;
        try {
            start = URI.create(url);
        } catch (IllegalArgumentException | NullPointerException e) {
            return Mono.error(e);
        }
        if (start.getScheme() == null) {
            return Mono.error(new IllegalArgumentException("Feed URL must be absolute: " + url));
        }
        String effectiveSourceId = sourceId == null || sourceId.isBlank() ? UNKNOWN_SOURCE_ID : sourceId;
        return Mono.defer(() -> {
            long startNanos = System.nanoTime();
            Set<URI> visited = new HashSet<>();
            visited.add(start);
            List<String> chain = new ArrayList<>();
            chain.add(FeedRedirectPolicy.sanitize(start));
            return fetch(effectiveSourceId, start, timeout, maxBytes, visited, 0, chain).doFinally(signal ->
                recordFetchDuration(effectiveSourceId, Duration.ofNanos(System.nanoTime() - startNanos))
            );
        });
    }

    private Mono<String> fetch(
        String sourceId,
        URI current,
        Duration timeout,
        int maxBytes,
        Set<URI> visited,
        int hops,
        List<String> chain
    ) {
        return webClient
            .get()
            .uri(current)
            .header(HttpHeaders.USER_AGENT, DEFAULT_USER_AGENT)
            .exchangeToMono(response -> {
                HttpStatusCode statusCode = response.statusCode();
                int status = statusCode.value();
                if (statusCode.is2xxSuccessful()) {
                    return readBounded(current, response, maxBytes).map(body -> new String(body, StandardCharsets.UTF_8));
                }
                if (REDIRECT_STATUSES.contains(status)) {
                    String location = response.headers().asHttpHeaders().getFirst(HttpHeaders.LOCATION);
                    return response
                        .releaseBody()
                        .then(
                            Mono.defer(() -> followRedirect(sourceId, current, status, location, timeout, maxBytes, visited, hops, chain))
                        );
                }
                return response.releaseBody().then(Mono.<String>error(new FeedHttpException(status, current.toString())));
            })
            .timeout(timeout);
    }

    /**
     * Reads the response body while enforcing {@code maxBytes} during the read: an oversized {@code Content-Length}
     * rejects before reading, otherwise the stream is aborted as soon as accumulated bytes exceed the cap. Every
     * buffer is released on success, overflow and cancellation.
     */
    private Mono<byte[]> readBounded(URI uri, ClientResponse response, int maxBytes) {
        long contentLength = response.headers().asHttpHeaders().getContentLength();
        if (contentLength > maxBytes) {
            return response.releaseBody().then(Mono.error(payloadTooLarge(uri, contentLength, maxBytes)));
        }
        return Mono.defer(() -> {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            long[] total = { 0 };
            return response
                .bodyToFlux(DataBuffer.class)
                .doOnDiscard(DataBuffer.class, DataBufferUtils::release)
                .handle((buffer, sink) -> {
                    try {
                        int readable = buffer.readableByteCount();
                        long next = total[0] + readable;
                        if (next > maxBytes) {
                            sink.error(payloadTooLarge(uri, next, maxBytes));
                            return;
                        }
                        byte[] chunk = new byte[readable];
                        buffer.read(chunk);
                        out.write(chunk, 0, chunk.length);
                        total[0] = next;
                    } finally {
                        DataBufferUtils.release(buffer);
                    }
                })
                .then(Mono.fromSupplier(out::toByteArray));
        });
    }

    private static FeedPayloadTooLargeException payloadTooLarge(URI uri, long actualBytes, int maxBytes) {
        int actual = (int) Math.min(actualBytes, Integer.MAX_VALUE);
        return new FeedPayloadTooLargeException(uri.toString(), actual, maxBytes);
    }

    private Mono<String> followRedirect(
        String sourceId,
        URI current,
        int status,
        String location,
        Duration timeout,
        int maxBytes,
        Set<URI> visited,
        int hops,
        List<String> chain
    ) {
        if (location == null || location.isBlank()) {
            return Mono.error(
                new FeedRedirectException(
                    "Redirect from " + FeedRedirectPolicy.sanitize(current) + " returned HTTP " + status + " without a Location header"
                )
            );
        }
        if (hops >= FeedRedirectPolicy.MAX_HOPS) {
            return Mono.error(
                new FeedRedirectException("Exceeded maximum redirect hops (" + FeedRedirectPolicy.MAX_HOPS + ") for " + chain)
            );
        }
        URI next;
        try {
            next = FeedRedirectPolicy.next(current, location, visited, allowPrivateRedirectTargets).target();
        } catch (IllegalArgumentException e) {
            return Mono.error(new FeedRedirectException(e.getMessage(), e));
        }
        recordRedirect(sourceId, status);
        visited.add(next);
        List<String> nextChain = new ArrayList<>(chain);
        nextChain.add(status + " " + FeedRedirectPolicy.sanitize(next));
        LOG.info(
            "Feed redirect sourceId={} originalUrl={} finalUrl={} statusChain={}",
            sourceId,
            chain.get(0),
            FeedRedirectPolicy.sanitize(next),
            nextChain
        );
        return Mono.defer(() -> fetch(sourceId, next, timeout, maxBytes, visited, hops + 1, nextChain));
    }

    private void recordRedirect(String sourceId, int status) {
        registry.counter(REDIRECT_METRIC, "source", sourceId, "status", String.valueOf(status)).increment();
    }

    private void recordFetchDuration(String sourceId, Duration duration) {
        registry.timer(FETCH_DURATION_METRIC, "source", sourceId).record(duration);
    }

    public static class FeedRedirectException extends RuntimeException {

        public FeedRedirectException(String message) {
            super(message);
        }

        public FeedRedirectException(String message, Throwable cause) {
            super(message, cause);
        }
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
