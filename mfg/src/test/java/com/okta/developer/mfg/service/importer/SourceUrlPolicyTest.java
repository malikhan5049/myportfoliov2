package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class SourceUrlPolicyTest {

    @Test
    void pins_the_index_path_suffixes() {
        assertThat(SourceUrlPolicy.INDEX_PATH_SUFFIXES).containsExactly(
            "/offers",
            "/all-offers",
            "/special-offers",
            "/credit-cards/offers",
            "/card-offers1",
            "/offers.html",
            "/deals"
        );
    }

    @Test
    void rejects_a_root_or_index_page() {
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://example.com/"))).isFalse();
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://bank.example/offers/"))).isFalse();
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://bank.example/en/personal-banking/credit-cards/offers"))).isFalse();
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://bank.example/ALL-OFFERS/"))).isFalse();
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://bank.example/special-offers"))).isFalse();
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://bank.example/card-offers1"))).isFalse();
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://bank.example/offers.html"))).isFalse();
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://bank.example/deals/"))).isFalse();
    }

    @Test
    void accepts_a_specific_offer_page() {
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://bank.example/en/offers/merchant/coffee-20-off"))).isTrue();
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://bank.example/promo/coffee-20-off/"))).isTrue();
    }

    @Test
    void rejects_a_non_http_scheme() {
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("ftp://bank.example/offers/coffee-20-off"))).isFalse();
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("mailto:offers@bank.example"))).isFalse();
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("javascript:alert(1)"))).isFalse();
    }

    @Test
    void rejects_a_blank_or_root_only_path() {
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://bank.example"))).isFalse();
        assertThat(SourceUrlPolicy.isSpecificOfferPage(URI.create("https://bank.example/"))).isFalse();
        assertThat(SourceUrlPolicy.isSpecificOfferPage((URI) null)).isFalse();
    }
}
