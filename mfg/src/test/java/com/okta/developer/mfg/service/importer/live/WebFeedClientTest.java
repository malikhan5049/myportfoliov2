package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.Exceptions;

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
}
