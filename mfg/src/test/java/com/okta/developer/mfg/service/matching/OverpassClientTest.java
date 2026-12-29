package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.okta.developer.mfg.config.NearbyProperties;
import com.okta.developer.mfg.repository.GeoBox;
import com.okta.developer.mfg.repository.OsmPlaceRow;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import tools.jackson.databind.json.JsonMapper;

class OverpassClientTest {

    private static final GeoBox BOX = new GeoBox(24.6, 24.8, 46.5, 46.8);
    private static final int DEFAULT_TIMEOUT_MILLIS = 4000;

    private HttpServer server;
    private ExecutorService executor;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
        executor.shutdownNow();
    }

    private String url(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    private OverpassClient client(String path, int timeoutMillis) {
        NearbyProperties properties = new NearbyProperties(
            15000,
            new NearbyProperties.OverpassProperties(true, url(path), 24, 7, timeoutMillis, 1, 2000L, 120)
        );
        return new OverpassClient(WebClient.builder(), new OverpassResponseParser(JsonMapper.builder().build()), properties);
    }

    private static byte[] fixtureBytes() {
        try (InputStream in = OverpassClientTest.class.getResourceAsStream("/fixtures/offers/overpass-riyadh.json")) {
            assertThat(in).as("overpass-riyadh.json fixture on classpath").isNotNull();
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String body(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    @Test
    void posts_form_data_query_and_parses_fixture_response() {
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        server.createContext("/api/interpreter", exchange -> {
            method.set(exchange.getRequestMethod());
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            requestBody.set(body(exchange));
            respond(exchange, 200, fixtureBytes());
        });
        server.start();

        List<OsmPlaceRow> places = client("/api/interpreter", DEFAULT_TIMEOUT_MILLIS).fetch(BOX).block();

        assertThat(places).hasSize(9);
        assertThat(method.get()).isEqualTo("POST");
        assertThat(contentType.get()).startsWith("application/x-www-form-urlencoded");
        assertThat(requestBody.get()).startsWith("data=");
        String decodedQuery = URLDecoder.decode(requestBody.get().substring("data=".length()), StandardCharsets.UTF_8);
        assertThat(decodedQuery).startsWith("[out:json][timeout:4];");
        assertThat(decodedQuery).contains("nwr[\"name\"][\"shop\"](24.6,46.5,24.8,46.8);");
        assertThat(decodedQuery).endsWith("out center tags;");
    }

    @Test
    void maps_429_and_504_with_retry_after_to_overpass_exception() {
        server.createContext("/429", exchange -> {
            exchange.getResponseHeaders().add("Retry-After", "7");
            body(exchange);
            respond(exchange, 429, "too many requests".getBytes(StandardCharsets.UTF_8));
        });
        server.createContext("/504", exchange -> {
            body(exchange);
            respond(exchange, 504, "gateway timeout".getBytes(StandardCharsets.UTF_8));
        });
        server.createContext("/500", exchange -> {
            body(exchange);
            respond(exchange, 500, "server error".getBytes(StandardCharsets.UTF_8));
        });
        server.start();

        OverpassClient.OverpassException tooMany = catchThrowableOfType(
            () -> client("/429", DEFAULT_TIMEOUT_MILLIS).fetch(BOX).block(),
            OverpassClient.OverpassException.class
        );
        assertThat(tooMany).isNotNull();
        assertThat(tooMany.statusCode()).isEqualTo(429);
        assertThat(tooMany.retryAfterMillis()).isEqualTo(7000L);
        assertThat(tooMany).hasMessageContaining("429");

        OverpassClient.OverpassException gatewayTimeout = catchThrowableOfType(
            () -> client("/504", DEFAULT_TIMEOUT_MILLIS).fetch(BOX).block(),
            OverpassClient.OverpassException.class
        );
        assertThat(gatewayTimeout).isNotNull();
        assertThat(gatewayTimeout.statusCode()).isEqualTo(504);
        assertThat(gatewayTimeout.retryAfterMillis()).isNull();

        OverpassClient.OverpassException serverError = catchThrowableOfType(
            () -> client("/500", DEFAULT_TIMEOUT_MILLIS).fetch(BOX).block(),
            OverpassClient.OverpassException.class
        );
        assertThat(serverError).isNotNull();
        assertThat(serverError.statusCode()).isEqualTo(500);
        assertThat(serverError.retryAfterMillis()).isNull();
    }

    @Test
    void maps_504_with_retry_after_seconds_to_millis() {
        server.createContext("/504-retry", exchange -> {
            exchange.getResponseHeaders().add("Retry-After", " 3 ");
            body(exchange);
            respond(exchange, 504, "gateway timeout".getBytes(StandardCharsets.UTF_8));
        });
        server.start();

        OverpassClient.OverpassException exception = catchThrowableOfType(
            () -> client("/504-retry", DEFAULT_TIMEOUT_MILLIS).fetch(BOX).block(),
            OverpassClient.OverpassException.class
        );

        assertThat(exception).isNotNull();
        assertThat(exception.statusCode()).isEqualTo(504);
        assertThat(exception.retryAfterMillis()).isEqualTo(3000L);
    }

    @Test
    void times_out_after_configured_total_timeout() {
        server.createContext("/slow", exchange -> {
            try {
                body(exchange);
                Thread.sleep(3000);
                respond(exchange, 200, fixtureBytes());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException ignored) {
                // client closed the connection after timing out
            }
        });
        server.start();

        long started = System.nanoTime();
        OverpassClient.OverpassException timeout = catchThrowableOfType(
            () -> client("/slow", 300).fetch(BOX).block(),
            OverpassClient.OverpassException.class
        );
        long elapsedMillis = (System.nanoTime() - started) / 1_000_000L;

        assertThat(timeout).isNotNull();
        assertThat(timeout.statusCode()).isZero();
        assertThat(timeout.retryAfterMillis()).isNull();
        assertThat(elapsedMillis).isLessThan(2500L);
    }

    @Test
    void parses_retry_after_header_defensively() {
        assertThat(OverpassClient.parseRetryAfterMillis(null)).isNull();
        assertThat(OverpassClient.parseRetryAfterMillis("")).isNull();
        assertThat(OverpassClient.parseRetryAfterMillis("Wed, 21 Oct 2026 07:28:00 GMT")).isNull();
        assertThat(OverpassClient.parseRetryAfterMillis("-5")).isNull();
        assertThat(OverpassClient.parseRetryAfterMillis("7")).isEqualTo(7000L);
        assertThat(OverpassClient.parseRetryAfterMillis(" 12 ")).isEqualTo(12000L);
    }
}
