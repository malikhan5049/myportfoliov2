package com.okta.developer.mfg.service.metering;

import com.okta.developer.mfg.config.MeteringProperties;
import com.okta.developer.mfg.config.MeteringProperties.FeatureQuota;
import com.okta.developer.mfg.repository.MeteringRepository;
import com.okta.developer.mfg.service.ledger.ConfirmService;
import com.okta.developer.mfg.service.ledger.LedgerViews.LedgerResponse;
import com.okta.developer.mfg.service.metering.MeteringViews.EntitlementsResponse;
import com.okta.developer.mfg.service.metering.MeteringViews.FeatureEntitlement;
import com.okta.developer.mfg.service.metering.MeteringViews.UsageResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Resolves entitlements per configured feature for the UTC calendar month and records metered usage. Limits and cost
 * units come from {@link MeteringProperties} only; earned credits are derived on read from confirmed redemptions.
 */
@Service
public class MeteringService {

    private final MeteringRepository repository;
    private final ConfirmService confirmService;
    private final MeteringProperties properties;
    private final Clock clock;

    public MeteringService(MeteringRepository repository, ConfirmService confirmService, MeteringProperties properties, Clock clock) {
        this.repository = repository;
        this.confirmService = confirmService;
        this.properties = properties;
        this.clock = clock;
    }

    public Mono<EntitlementsResponse> entitlements(String userKey) {
        Instant now = clock.instant();
        QuotaPolicy.Period period = QuotaPolicy.periodFor(now);
        List<String> features = properties.features().keySet().stream().sorted().toList();
        return confirmService
            .ledger(userKey)
            .map(LedgerResponse::credits)
            .flatMap(credits ->
                Flux.fromIterable(features)
                    .concatMap(feature -> {
                        FeatureQuota quota = properties.features().get(feature);
                        return repository
                            .sumUsage(userKey, feature, period.start(), period.end())
                            .map(used ->
                                toFeatureEntitlement(QuotaPolicy.evaluate(feature, quota.limit(), quota.costUnits(), used, credits))
                            );
                    })
                    .collectList()
                    .map(list -> new EntitlementsResponse(list, period.start(), period.end()))
            );
    }

    public Mono<UsageResponse> record(String userKey, String feature) {
        Optional<FeatureQuota> maybeQuota = properties.quota(feature);
        if (maybeQuota.isEmpty()) {
            return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown metered feature"));
        }
        FeatureQuota quota = maybeQuota.get();
        Instant now = clock.instant();
        QuotaPolicy.Period period = QuotaPolicy.periodFor(now);
        return confirmService
            .ledger(userKey)
            .map(LedgerResponse::credits)
            .flatMap(credits ->
                repository.sumUsage(userKey, feature, period.start(), period.end()).flatMap(used -> {
                    QuotaPolicy.Entitlement current = QuotaPolicy.evaluate(feature, quota.limit(), quota.costUnits(), used, credits);
                    if (!current.allowed()) {
                        return Mono.just(toUsageResponse(current, false, period));
                    }
                    QuotaPolicy.Entitlement updated = QuotaPolicy.evaluate(
                        feature,
                        quota.limit(),
                        quota.costUnits(),
                        used + quota.costUnits(),
                        credits
                    );
                    return repository
                        .insertUsage(userKey, feature, quota.costUnits(), now)
                        .thenReturn(toUsageResponse(updated, true, period));
                })
            );
    }

    private static FeatureEntitlement toFeatureEntitlement(QuotaPolicy.Entitlement entitlement) {
        return new FeatureEntitlement(
            entitlement.feature(),
            entitlement.limit(),
            entitlement.costUnits(),
            entitlement.used(),
            entitlement.earnedCredits(),
            entitlement.allowance(),
            entitlement.remaining(),
            entitlement.allowed()
        );
    }

    private static UsageResponse toUsageResponse(QuotaPolicy.Entitlement entitlement, boolean allowed, QuotaPolicy.Period period) {
        return new UsageResponse(
            allowed,
            entitlement.feature(),
            entitlement.costUnits(),
            entitlement.used(),
            entitlement.limit(),
            entitlement.earnedCredits(),
            entitlement.remaining(),
            period.start(),
            period.end()
        );
    }
}
