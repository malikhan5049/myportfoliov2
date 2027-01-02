package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;

class WebFeedClientTest {

    private HttpServer server;
    private ExecutorService executor;
    private WebFeedClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        client = new WebFeedClient(WebClient.builder());
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
        executor.shutdownNow();
    }

    private String url(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    @Test
    void returns_body_and_sends_default_user_agent() {
        AtomicReference<String> userAgent = new AtomicReference<>();
        AtomicReference<String> method = new AtomicReference<>();
        server.createContext("/feed", exchange -> {
            userAgent.set(exchange.getRequestHeaders().getFirst(HttpHeaders.USER_AGENT));
            method.set(exchange.getRequestMethod());
            respond(exchange, 200, "{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
        });
        server.start();

        String body = client.getText(url("/feed"), Duration.ofSeconds(5), 1024).block();

        assertThat(body).isEqualTo("{\"ok\":true}");
        assertThat(method.get()).isEqualTo("GET");
        assertThat(userAgent.get()).isEqualTo(WebFeedClient.DEFAULT_USER_AGENT);
    }

    @Test
    void rejects_non_2xx_responses_with_status_code() {
        server.createContext("/not-found", exchange -> respond(exchange, 404, "missing".getBytes(StandardCharsets.UTF_8)));
        server.createContext("/error", exchange -> respond(exchange, 500, "boom".getBytes(StandardCharsets.UTF_8)));
        server.start();

        Throwable notFound = catchThrowable(() -> client.getText(url("/not-found"), Duration.ofSeconds(5), 1024).block());
        assertThat(notFound).isInstanceOf(WebFeedClient.FeedHttpException.class).hasMessageContaining("404");
        assertThat(((WebFeedClient.FeedHttpException) notFound).statusCode()).isEqualTo(404);

        Throwable serverError = catchThrowable(() -> client.getText(url("/error"), Duration.ofSeconds(5), 1024).block());
        assertThat(serverError).isInstanceOf(WebFeedClient.FeedHttpException.class).hasMessageContaining("500");
        assertThat(((WebFeedClient.FeedHttpException) serverError).statusCode()).isEqualTo(500);
    }

    @Test
    void rejects_body_larger_than_max_bytes() {
        byte[] body = new byte[128];
        Arrays.fill(body, (byte) 'a');
        server.createContext("/large", exchange -> respond(exchange, 200, body));
        server.start();

        Throwable thrown = catchThrowable(() -> client.getText(url("/large"), Duration.ofSeconds(5), 64).block());

        assertThat(thrown)
            .isInstanceOf(WebFeedClient.FeedPayloadTooLargeException.class)
            .hasMessageContaining("128")
            .hasMessageContaining("64");
        WebFeedClient.FeedPayloadTooLargeException tooLarge = (WebFeedClient.FeedPayloadTooLargeException) thrown;
        assertThat(tooLarge.actualBytes()).isEqualTo(128);
        assertThat(tooLarge.maxBytes()).isEqualTo(64);
    }

    private static void redirect(HttpExchange exchange, int status, String location) throws IOException {
        exchange.getResponseHeaders().add(HttpHeaders.LOCATION, location);
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }

    @Test
    void follows_301_to_200_and_records_redirect_metric() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        WebFeedClient redirectClient = new WebFeedClient(WebClient.builder(), registry, true);
        server.createContext("/old", exchange -> redirect(exchange, 301, "/feed"));
        server.createContext("/feed", exchange -> respond(exchange, 200, "ok".getBytes(StandardCharsets.UTF_8)));
        server.start();

        String body = redirectClient.getText("SAUDI_CAR_OFFERS", url("/old"), Duration.ofSeconds(5), 1024).block();

        assertThat(body).isEqualTo("ok");
        Counter counter = registry.find("mfg.feed.redirects").tags("source", "SAUDI_CAR_OFFERS", "status", "301").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);
    }

    @Test
    void returned_mono_is_resubscribable_across_redirects() {
        WebFeedClient redirectClient = new WebFeedClient(WebClient.builder(), true);
        server.createContext("/repeat-old", exchange -> redirect(exchange, 301, "/repeat-feed"));
        server.createContext("/repeat-feed", exchange -> respond(exchange, 200, "ok".getBytes(StandardCharsets.UTF_8)));
        server.start();

        Mono<String> fetch = redirectClient.getText(url("/repeat-old"), Duration.ofSeconds(5), 1024);

        assertThat(fetch.block()).isEqualTo("ok");
        assertThat(fetch.block()).isEqualTo("ok");
    }

    @Test
    void rejects_redirect_loop_and_fourth_hop() {
        WebFeedClient redirectClient = new WebFeedClient(WebClient.builder(), true);
        server.createContext("/loop", exchange -> redirect(exchange, 302, "/loop"));
        server.createContext("/h1", exchange -> redirect(exchange, 302, "/h2"));
        server.createContext("/h2", exchange -> redirect(exchange, 302, "/h3"));
        server.createContext("/h3", exchange -> redirect(exchange, 302, "/h4"));
        server.createContext("/h4", exchange -> redirect(exchange, 301, "/h5"));
        server.createContext("/h5", exchange -> respond(exchange, 200, "done".getBytes(StandardCharsets.UTF_8)));
        server.start();

        Throwable loop = catchThrowable(() -> redirectClient.getText(url("/loop"), Duration.ofSeconds(5), 1024).block());
        assertThat(Exceptions.unwrap(loop)).isInstanceOf(WebFeedClient.FeedRedirectException.class).hasMessageContaining("loop");

        Throwable hops = catchThrowable(() -> redirectClient.getText(url("/h1"), Duration.ofSeconds(5), 1024).block());
        assertThat(Exceptions.unwrap(hops)).isInstanceOf(WebFeedClient.FeedRedirectException.class).hasMessageContaining("hops");
    }

    @Test
    void rejects_invalid_scheme_and_credentials_in_redirect() {
        WebFeedClient redirectClient = new WebFeedClient(WebClient.builder(), true);
        server.createContext("/to-ftp", exchange -> redirect(exchange, 302, "ftp://b.example/feed"));
        server.createContext("/to-cred", exchange -> redirect(exchange, 302, "http://u:p@127.0.0.1/feed"));
        server.start();

        Throwable scheme = catchThrowable(() -> redirectClient.getText(url("/to-ftp"), Duration.ofSeconds(5), 1024).block());
        assertThat(Exceptions.unwrap(scheme)).isInstanceOf(WebFeedClient.FeedRedirectException.class).hasMessageContaining("scheme");

        Throwable credentials = catchThrowable(() -> redirectClient.getText(url("/to-cred"), Duration.ofSeconds(5), 1024).block());
        assertThat(Exceptions.unwrap(credentials))
            .isInstanceOf(WebFeedClient.FeedRedirectException.class)
            .hasMessageContaining("credentials");
    }

    @Test
    void rejects_oversized_redirected_response() {
        byte[] large = new byte[256];
        Arrays.fill(large, (byte) 'b');
        WebFeedClient redirectClient = new WebFeedClient(WebClient.builder(), true);
        server.createContext("/big", exchange -> redirect(exchange, 302, "/large"));
        server.createContext("/large", exchange -> respond(exchange, 200, large));
        server.start();

        Throwable thrown = catchThrowable(() -> redirectClient.getText(url("/big"), Duration.ofSeconds(5), 64).block());
        assertThat(Exceptions.unwrap(thrown))
            .isInstanceOf(WebFeedClient.FeedPayloadTooLargeException.class)
            .hasMessageContaining("256")
            .hasMessageContaining("64");
    }

    @Test
    void rejects_private_redirect_target_when_not_allowlisted() {
        WebFeedClient strictClient = new WebFeedClient(WebClient.builder());
        server.createContext("/strict-old", exchange -> redirect(exchange, 301, "/strict-feed"));
        server.createContext("/strict-feed", exchange -> respond(exchange, 200, "ok".getBytes(StandardCharsets.UTF_8)));
        server.start();

        Throwable thrown = catchThrowable(() -> strictClient.getText(url("/strict-old"), Duration.ofSeconds(5), 1024).block());
        assertThat(Exceptions.unwrap(thrown)).isInstanceOf(WebFeedClient.FeedRedirectException.class).hasMessageContaining("private");

        String direct = strictClient.getText(url("/strict-feed"), Duration.ofSeconds(5), 1024).block();
        assertThat(direct).isEqualTo("ok");
    }

    @Test
    void times_out_when_response_exceeds_timeout() {
        server.createContext("/slow", exchange -> {
            try {
                Thread.sleep(500);
                respond(exchange, 200, "late".getBytes(StandardCharsets.UTF_8));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException ignored) {
                // the client cancelled the timed-out exchange
            }
        });
        server.start();

        Throwable thrown = catchThrowable(() -> client.getText(url("/slow"), Duration.ofMillis(100), 1024).block());

        assertThat(thrown).isNotNull();
        assertThat(Exceptions.unwrap(thrown)).isInstanceOf(TimeoutException.class);
    }

    @Test
    void rejects_chunked_body_larger_than_max_bytes_while_streaming() {
        byte[] body = new byte[256];
        Arrays.fill(body, (byte) 'c');
        server.createContext("/chunked-large", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();

        Throwable thrown = catchThrowable(() -> client.getText(url("/chunked-large"), Duration.ofSeconds(5), 64).block());

        assertThat(Exceptions.unwrap(thrown)).isInstanceOf(WebFeedClient.FeedPayloadTooLargeException.class);
        WebFeedClient.FeedPayloadTooLargeException tooLarge = (WebFeedClient.FeedPayloadTooLargeException) Exceptions.unwrap(thrown);
        assertThat(tooLarge.actualBytes()).isGreaterThan(64);
        assertThat(tooLarge.maxBytes()).isEqualTo(64);
    }

    @Test
    void records_fetch_duration_tagged_by_source_on_success_and_failure() throws InterruptedException {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        WebFeedClient timedClient = new WebFeedClient(WebClient.builder(), registry, true);
        server.createContext("/timed-ok", exchange -> respond(exchange, 200, "ok".getBytes(StandardCharsets.UTF_8)));
        server.createContext("/timed-missing", exchange -> respond(exchange, 404, "missing".getBytes(StandardCharsets.UTF_8)));
        server.start();

        String body = timedClient.getText("SAUDI_CAR_OFFERS", url("/timed-ok"), Duration.ofSeconds(5), 1024).block();
        assertThat(body).isEqualTo("ok");

        Throwable thrown = catchThrowable(() ->
            timedClient.getText("SAUDI_CAR_OFFERS", url("/timed-missing"), Duration.ofSeconds(5), 1024).block()
        );
        assertThat(thrown).isInstanceOf(WebFeedClient.FeedHttpException.class);

        // Reactor runs the doFinally callback that records the duration after onError has unblocked block(),
        // so wait for the second sample instead of asserting immediately.
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        Timer timer = null;
        double observedCount = 0;
        while (System.nanoTime() < deadline) {
            timer = registry.find("mfg.feed.fetch.duration").tag("source", "SAUDI_CAR_OFFERS").timer();
            observedCount = timer == null ? 0 : timer.count();
            if (observedCount == 2L) {
                break;
            }
            Thread.sleep(10);
        }
        assertThat(observedCount).as("fetch duration samples after success and failure").isEqualTo(2L);
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(2L);
    }
}
