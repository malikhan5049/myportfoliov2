package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FeedRedirectPolicyTest {

    private static final URI CURRENT = URI.create("https://93.184.216.34/feed");

    @Test
    void allows_https_redirect_to_public_host() {
        var next = FeedRedirectPolicy.next(CURRENT, "https://93.184.216.35/feed.xml", Set.of(), false);
        assertThat(next.target()).isEqualTo(URI.create("https://93.184.216.35/feed.xml"));
    }

    @Test
    void resolves_relative_location_against_current_uri() {
        var next = FeedRedirectPolicy.next(CURRENT, "/feed.xml", Set.of(), false);
        assertThat(next.target()).isEqualTo(URI.create("https://93.184.216.34/feed.xml"));
    }

    @Test
    void rejects_missing_or_invalid_location() {
        assertThatThrownBy(() -> FeedRedirectPolicy.next(CURRENT, null, Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Location");
        assertThatThrownBy(() -> FeedRedirectPolicy.next(CURRENT, "   ", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Location");
        assertThatThrownBy(() -> FeedRedirectPolicy.next(CURRENT, "http://bad host/feed", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Location");
    }

    @Test
    void rejects_invalid_scheme_credentials_loop_and_private_target() {
        assertThatThrownBy(() -> FeedRedirectPolicy.next(CURRENT, "ftp://b.example/feed", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("scheme");
        assertThatThrownBy(() -> FeedRedirectPolicy.next(CURRENT, "https://u:p@93.184.216.35/feed", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("credentials");
        assertThatThrownBy(() -> FeedRedirectPolicy.next(CURRENT, CURRENT.toString(), Set.of(CURRENT), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("loop");
        assertThatThrownBy(() -> FeedRedirectPolicy.next(CURRENT, "http://127.0.0.1/feed", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("private");
        assertThatThrownBy(() -> FeedRedirectPolicy.next(CURRENT, "http://169.254.169.254/latest", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("private");
        assertThatThrownBy(() -> FeedRedirectPolicy.next(CURRENT, "http://10.0.0.5/feed", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("private");
        assertThatThrownBy(() -> FeedRedirectPolicy.next(CURRENT, "http://[::1]/feed", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("private");
        assertThat(FeedRedirectPolicy.next(CURRENT, "http://127.0.0.1/feed", Set.of(), true).target())
            .isEqualTo(URI.create("http://127.0.0.1/feed"));
    }

    @Test
    void exposes_max_hops_constant() {
        assertThat(FeedRedirectPolicy.MAX_HOPS).isEqualTo(3);
    }
}
