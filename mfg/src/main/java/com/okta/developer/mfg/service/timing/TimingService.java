package com.okta.developer.mfg.service.timing;

import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.OfferDetailRepository;
import com.okta.developer.mfg.repository.SaleSeasonRepository;
import java.time.Clock;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Loads the servable offer detail and all sale seasons, then delegates the pure timing ladder to
 * {@link TimingRules}. Unknown or unservable offers produce an empty {@link Mono}.
 */
@Service
public class TimingService {

    private final OfferDetailRepository offerDetails;
    private final SaleSeasonRepository saleSeasons;
    private final TimingRules timingRules;
    private final OfferLifecycleProperties properties;
    private final Clock clock;

    public TimingService(
        OfferDetailRepository offerDetails,
        SaleSeasonRepository saleSeasons,
        TimingRules timingRules,
        OfferLifecycleProperties properties,
        Clock clock
    ) {
        this.offerDetails = offerDetails;
        this.saleSeasons = saleSeasons;
        this.timingRules = timingRules;
        this.properties = properties;
        this.clock = clock;
    }

    public Mono<TimingAnswerView> answerForOffer(Long offerId) {
        return offerDetails.findServableById(offerId, properties.freshnessTtlDays()).flatMap(detail ->
            saleSeasons
                .findAll()
                .collectList()
                .map(seasons -> timingRules.answer(detail.id(), detail.branchCity(), detail.windows(), seasons, clock.instant()))
        );
    }
}
