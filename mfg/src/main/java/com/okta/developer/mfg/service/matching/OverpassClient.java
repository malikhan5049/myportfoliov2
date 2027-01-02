package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.config.NearbyProperties;
import com.okta.developer.mfg.repository.GeoBox;
import com.okta.developer.mfg.repository.OsmPlaceRow;
import io.netty.channel.ChannelOption;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

/**
 * HTTP client for the Overpass interpreter endpoint configured at {@code mfg.nearby.overpass.url}.
 *
 * <p>Each {@link #fetch(GeoBox)} call POSTs the Overpass QL query built by {@link OverpassQueryBuilder} as a
 * form-urlencoded {@code data=<query>} body. It uses a 1 second connect timeout and a total timeout of
 * {@code mfg.nearby.overpass.timeout-millis} (4 seconds by default), caps the buffered response size, and never
 * logs the query box coordinates.
 *
 * <p>HTTP {@code 429} and {@code 504} responses raise {@link OverpassException} carrying the status code and the
 * parsed {@code Retry-After} delta-seconds header (when present and valid); other non-2xx responses raise
 * {@link OverpassException} with a {@code null} retry delay. Network and timeout failures raise
 * {@link OverpassException} with status {@code 0}. A malformed body propagates as
 * {@link OverpassResponseException} for the caller to treat as a provider failure.
 */
@Component
public class OverpassClient {

    private static final Logger LOG = LoggerFactory.getLogger(OverpassClient.class);

    public static final int CONNECT_TIMEOUT_MILLIS = 1000;
    public static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;

    private final WebClient webClient;
    private final OverpassResponseParser parser;
    private final String url;
    private final Duration totalTimeout;

    public OverpassClient(WebClient.Builder builder, OverpassResponseParser parser, NearbyProperties properties) {
        this.parser = parser;
        NearbyProperties.OverpassProperties overpass = properties.overpass();
        this.url = overpass.url();
        this.totalTimeout = Duration.ofMillis(overpass.timeoutMillis());
        HttpClient httpClient = HttpClient
            .create()
            .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, CONNECT_TIMEOUT_MILLIS)
            .responseTimeout(totalTimeout);
        this.webClient = builder
            .clone()
            .clientConnector(new ReactorClientHttpConnector(httpClient))
            .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(MAX_RESPONSE_BYTES))
            .build();
    }

    /**
     * Fetches and parses nearby Overpass places within the supplied bounding box.
     *
     * @param box geographic bounding box around the search centre
     * @return parsed places; empty when the provider returns no valid elements
     */
    public Mono<List<OsmPlaceRow>> fetch(GeoBox box) {
        String query = OverpassQueryBuilder.build(box);
        String formBody = "data=" + URLEncoder.encode(query, StandardCharsets.UTF_8);
        return webClient
            .post()
            .uri(url)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .bodyValue(formBody)
            .exchangeToMono(response -> {
                HttpStatusCode statusCode = response.statusCode();
                int status = statusCode.value();
                if (statusCode.is2xxSuccessful()) {
                    return response.bodyToMono(String.class).defaultIfEmpty("").map(parser::parse);
                }
                HttpHeaders headers = response.headers().asHttpHeaders();
                Long retryAfterMillis = status == 429 || status == 504
                    ? parseRetryAfterMillis(headers.getFirst(HttpHeaders.RETRY_AFTER))
                    : null;
                LOG.debug("Overpass provider returned HTTP {}", status);
                return response.releaseBody().then(Mono.<List<OsmPlaceRow>>error(new OverpassException(status, retryAfterMillis)));
            })
            .timeout(totalTimeout)
            .onErrorMap(
                error -> !(error instanceof OverpassException) && !(error instanceof OverpassResponseException),
                error -> new OverpassException(0, null, error)
            );
    }

    /**
     * Parses an HTTP {@code Retry-After} header expressed as delta-seconds into milliseconds.
     *
     * @param header raw header value; may be {@code null} or malformed
     * @return delay in milliseconds, or {@code null} when absent, non-numeric, negative or overflowing
     */
    static Long parseRetryAfterMillis(String header) {
        if (header == null) {
            return null;
        }
        String trimmed = header.trim();
        if (trimmed.isEmpty() || !trimmed.chars().allMatch(Character::isDigit)) {
            return null;
        }
        try {
            long seconds = Long.parseLong(trimmed);
            return Math.multiplyExact(seconds, 1000L);
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    /** Failure raised by {@link OverpassClient}; status {@code 0} means a network or timeout failure. */
    public static class OverpassException extends RuntimeException {

        private final int statusCode;
        private final Long retryAfterMillis;

        public OverpassException(int statusCode, Long retryAfterMillis) {
            super(message(statusCode));
            this.statusCode = statusCode;
            this.retryAfterMillis = retryAfterMillis;
        }

        public OverpassException(int statusCode, Long retryAfterMillis, Throwable cause) {
            super(message(statusCode), cause);
            this.statusCode = statusCode;
            this.retryAfterMillis = retryAfterMillis;
        }

        private static String message(int statusCode) {
            return statusCode == 0 ? "Overpass request failed" : "Overpass request returned HTTP " + statusCode;
        }

        public int statusCode() {
            return statusCode;
        }

        public Long retryAfterMillis() {
            return retryAfterMillis;
        }
    }
}
