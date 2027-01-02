package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.repository.OfferSummary;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AffiliateRankingGuardTest {

    private static final Instant NOW = Instant.parse("2027-01-02T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final OfferRankingService ranking = new OfferRankingService(CLOCK);

    private static OfferSummary offer(long id, String program, boolean disclosure) {
        return new OfferSummary(
            id,
            "offer-" + id,
            "Offer " + id,
            null,
            null,
            null,
            OfferCategory.GROCERY,
            OfferChannel.ONLINE,
            OfferCondition.SERVICE,
            null,
            null,
            "SAR",
            null,
            null,
            "merchant-" + id,
            "Merchant " + id,
            null,
            null,
            null,
            null,
            null,
            "https://example.test/offers/" + id,
            NOW,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            "SA",
            "COUNTRY",
            null,
            "Source",
            null,
            null,
            100,
            "dedupe-" + id,
            NOW,
            "SEED",
            List.of(),
            List.of(),
            List.of(),
            null,
            null,
            null,
            program,
            disclosure
        );
    }

    @Test
    void affiliate_metadata_does_not_change_ranking_order() {
        OfferSummary affiliate = offer(1, "amazon-sa", true);
        OfferSummary plain = offer(2, null, false);

        assertThat(ranking.rank(List.of(plain, affiliate), null))
            .extracting(OfferSummary::id)
            .containsExactly(1L, 2L);
        assertThat(ranking.rank(List.of(affiliate, plain), null))
            .extracting(OfferSummary::id)
            .containsExactly(1L, 2L);
    }

    @Test
    void worse_ranked_high_affiliate_offer_stays_below_better_non_affiliate_offer() {
        OfferSummary plain = offer(1, null, false);
        OfferSummary highAffiliate = offer(2, "amazon-sa", true);

        assertThat(ranking.rank(List.of(highAffiliate, plain), null))
            .extracting(OfferSummary::id)
            .containsExactly(1L, 2L);
    }

    @Test
    void ranking_service_source_has_no_affiliate_or_commission_coupling() throws Exception {
        Path source = Path.of("src/main/java/com/okta/developer/mfg/service/search/OfferRankingService.java");
        if (!Files.exists(source)) {
            source = Path.of("mfg/src/main/java/com/okta/developer/mfg/service/search/OfferRankingService.java");
        }
        String text = Files.readString(source).toLowerCase(Locale.ROOT);

        assertThat(text).doesNotContain("affiliate");
        assertThat(text).doesNotContain("commission");
    }
}
