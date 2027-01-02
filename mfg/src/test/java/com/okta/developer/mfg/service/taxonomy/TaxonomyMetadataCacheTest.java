package com.okta.developer.mfg.service.taxonomy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.repository.OfferCandidateRepository;
import com.okta.developer.mfg.repository.TaxonomyRepository;
import com.okta.developer.mfg.repository.TaxonomyTerm;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

class TaxonomyMetadataCacheTest {

    private static final Instant START = Instant.parse("2026-12-29T10:00:00Z");

    private final TaxonomyRepository repository = mock(TaxonomyRepository.class);
    private final OfferTaxonomyClassifier classifier = mock(OfferTaxonomyClassifier.class);
    private final OfferCandidateRepository candidates = mock(OfferCandidateRepository.class);

    @Test
    void active_terms_are_cached_for_sixty_seconds() {
        MutableClock clock = new MutableClock(START);
        TaxonomyTerm term = new TaxonomyTerm("food_drink", "DOMAIN", null, "Food & drink", "Food & drink AR", 10, true);
        when(repository.findActiveTerms()).thenReturn(Flux.just(term));
        OfferTaxonomyService service = new OfferTaxonomyService(repository, classifier, candidates, clock);

        List<TaxonomyTerm> first = service.activeTerms().block();
        clock.advance(Duration.ofSeconds(59));
        List<TaxonomyTerm> second = service.activeTerms().block();

        assertThat(first).containsExactly(term);
        assertThat(second).containsExactly(term);
        verify(repository, times(1)).findActiveTerms();

        clock.advance(Duration.ofSeconds(2));
        List<TaxonomyTerm> third = service.activeTerms().block();

        assertThat(third).containsExactly(term);
        verify(repository, times(2)).findActiveTerms();
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
