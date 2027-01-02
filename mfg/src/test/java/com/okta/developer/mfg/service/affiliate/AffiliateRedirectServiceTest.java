package com.okta.developer.mfg.service.affiliate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.AffiliateProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.AffiliateClickRepository;
import com.okta.developer.mfg.repository.OfferDetailRepository;
import com.okta.developer.mfg.repository.OfferRedirectTarget;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

class AffiliateRedirectServiceTest {

    private static final Instant NOW = Instant.parse("2027-01-02T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private OfferDetailRepository offers;
    private AffiliateClickRepository clicks;
    private OfferLifecycleProperties lifecycle;

    @BeforeEach
    void setUp() {
        offers = mock(OfferDetailRepository.class);
        clicks = mock(AffiliateClickRepository.class);
        lifecycle = mock(OfferLifecycleProperties.class);
        when(lifecycle.freshnessTtlDays()).thenReturn(7);
        when(clicks.record(anyLong(), anyString(), any(), any(), anyString(), any())).thenReturn(Mono.empty());
    }

    private static OfferRedirectTarget target(String sourceUrl, String deepLink, String destinationUrl, String program) {
        return new OfferRedirectTarget(
            1L,
            "offer-1",
            sourceUrl,
            deepLink,
            "amazon-sa",
            program,
            destinationUrl,
            "merchant-slug"
        );
    }

    private AffiliateRedirectService service(AffiliateProperties properties) {
        return new AffiliateRedirectService(offers, clicks, properties, lifecycle, CLOCK);
    }

    private static AffiliateProperties enabledWithTemplate(String template) {
        return new AffiliateProperties(
            true,
            "test-salt",
            Map.of(
                "amazon-sa",
                new AffiliateProperties.ProgramConfig(
                    "amazon-sa",
                    "amazon-associates",
                    true,
                    "example-tag-20",
                    "tag",
                    template
                )
            )
        );
    }

    @Test
    void missing_offer_is_404() {
        when(offers.findRedirectTargetById(eq(1L), anyInt())).thenReturn(Mono.empty());

        assertThatThrownBy(() -> service(new AffiliateProperties()).redirect(1L, null, "ua", "1.2.3.4", NOW).block())
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error -> ((ResponseStatusException) error).getStatusCode())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void disabled_configuration_redirects_to_raw_destination_without_tracking() {
        when(offers.findRedirectTargetById(eq(1L), anyInt()))
            .thenReturn(Mono.just(target("https://example.test/source", null, "https://example.test/dest", "amazon-sa")));

        ResponseEntity<Void> response = service(new AffiliateProperties())
            .redirect(1L, null, "ua", "1.2.3.4", NOW)
            .block();

        assertThat(response).isNotNull();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation()).isEqualTo(URI.create("https://example.test/dest"));
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
    }

    @Test
    void enabled_template_uses_placeholder_tag_and_encoded_destination() {
        when(offers.findRedirectTargetById(eq(1L), anyInt()))
            .thenReturn(Mono.just(target("https://example.test/source", null, "https://example.test/dest?a=1", "AMAZON-SA")));
        String template = "https://tracker.example.test/go?tag={tag}&u={url}&o={offerId}";

        ResponseEntity<Void> response = service(enabledWithTemplate(template))
            .redirect(1L, "anon-1", "TestAgent/1", "1.2.3.4", NOW)
            .block();

        assertThat(response).isNotNull();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        String location = response.getHeaders().getLocation().toString();
        assertThat(location).contains("tag=example-tag-20");
        assertThat(location).contains("u=https%3A%2F%2Fexample.test%2Fdest%3Fa%3D1");
        assertThat(location).contains("o=1");
    }

    @Test
    void enabled_tag_appends_query_parameter_and_preserves_existing_query_and_fragment() {
        when(offers.findRedirectTargetById(eq(1L), anyInt()))
            .thenReturn(
                Mono.just(
                    target("https://example.test/source", null, "https://example.test/dest?ref=abc#frag", "amazon-sa")
                )
            );

        ResponseEntity<Void> response = service(enabledWithTemplate(""))
            .redirect(1L, null, "ua", "1.2.3.4", NOW)
            .block();

        assertThat(response).isNotNull();
        String location = response.getHeaders().getLocation().toString();
        assertThat(location).contains("ref=abc");
        assertThat(location).contains("tag=example-tag-20");
        assertThat(location).endsWith("#frag");
    }

    @Test
    void invalid_scheme_is_rejected_and_never_redirected() {
        when(offers.findRedirectTargetById(eq(1L), anyInt()))
            .thenReturn(Mono.just(target("https://example.test/source", null, "javascript:alert(1)", "amazon-sa")));

        assertThatThrownBy(() -> service(enabledWithTemplate("")).redirect(1L, null, "ua", "1.2.3.4", NOW).block())
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error -> ((ResponseStatusException) error).getStatusCode())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void click_is_recorded_with_anonymised_hash_and_timestamp() {
        when(offers.findRedirectTargetById(eq(1L), anyInt()))
            .thenReturn(Mono.just(target("https://example.test/source", null, "https://example.test/dest", "amazon-sa")));

        ResponseEntity<Void> response = service(enabledWithTemplate(""))
            .redirect(1L, "anon-1", "TestAgent/1", "1.2.3.4", NOW)
            .block();

        assertThat(response).isNotNull();
        verify(clicks).record(eq(1L), eq("offer-1"), eq("amazon-sa"), eq("amazon-sa"), anyString(), eq(NOW));
        String expectedHash = AffiliateRedirectService.sessionHash("anon-1", "TestAgent/1", NOW, "test-salt");
        assertThat(expectedHash).hasSize(64);
        assertThat(expectedHash).doesNotContain("1.2.3.4").doesNotContain("TestAgent");
        verify(clicks).record(eq(1L), eq("offer-1"), eq("amazon-sa"), eq("amazon-sa"), eq(expectedHash), eq(NOW));
    }

    @Test
    void click_logging_failure_still_redirects() {
        when(offers.findRedirectTargetById(eq(1L), anyInt()))
            .thenReturn(Mono.just(target("https://example.test/source", null, "https://example.test/dest", "amazon-sa")));
        when(clicks.record(anyLong(), anyString(), any(), any(), anyString(), any()))
            .thenReturn(Mono.error(new RuntimeException("db down")));

        ResponseEntity<Void> response = service(new AffiliateProperties())
            .redirect(1L, null, "ua", "1.2.3.4", NOW)
            .block();

        assertThat(response).isNotNull();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation()).isEqualTo(URI.create("https://example.test/dest"));
    }

    @Test
    void template_without_url_placeholder_falls_back_to_untracked_destination() {
        when(offers.findRedirectTargetById(eq(1L), anyInt()))
            .thenReturn(Mono.just(target("https://example.test/source", null, "https://example.test/dest", "amazon-sa")));

        ResponseEntity<Void> response = service(enabledWithTemplate("https://tracker.example.test/go?tag={tag}"))
            .redirect(1L, null, "ua", "1.2.3.4", NOW)
            .block();

        assertThat(response).isNotNull();
        assertThat(response.getHeaders().getLocation()).isEqualTo(URI.create("https://example.test/dest"));
    }

    @Test
    void valid_deep_link_is_used_before_source_url() {
        when(offers.findRedirectTargetById(eq(1L), anyInt()))
            .thenReturn(Mono.just(target("https://example.test/source", "https://example.test/deep", null, null)));

        ResponseEntity<Void> response = service(new AffiliateProperties())
            .redirect(1L, null, "ua", "1.2.3.4", NOW)
            .block();

        assertThat(response).isNotNull();
        assertThat(response.getHeaders().getLocation()).isEqualTo(URI.create("https://example.test/deep"));
    }
}
