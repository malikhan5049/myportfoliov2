package com.okta.developer.mfg.service.identity;

import com.okta.developer.mfg.repository.IdentityRepository;
import com.okta.developer.mfg.repository.MergeRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/**
 * Merges an anonymous identity into a signed-in subject in one transaction: a conditional tombstone of the
 * {@code anonymous_key} row picks the single winner among concurrent callers, and only that winner re-keys the five
 * owned tables. Replays read the tombstone state instead of moving rows again. {@code savings_event} is never moved.
 */
@Service
public class MergeService {

    private final TransactionalOperator tx;
    private final IdentityRepository identityRepository;
    private final MergeRepository mergeRepository;

    public MergeService(
        TransactionalOperator tx,
        IdentityRepository identityRepository,
        MergeRepository mergeRepository
    ) {
        this.tx = tx;
        this.identityRepository = identityRepository;
        this.mergeRepository = mergeRepository;
    }

    public Mono<MergeResponse> merge(String subject, String anonToken) {
        if (anonToken == null || anonToken.isBlank()) {
            return Mono.just(new MergeResponse(MergeResponse.NO_ANONYMOUS_KEY, subject, false));
        }
        String keyHash = IdentityKeys.hashToken(anonToken);
        String fromUserKey = IdentityKeys.anonUserKey(anonToken);
        Instant now = Instant.now();
        return tx.transactional(
            identityRepository
                .tombstoneIfActive(keyHash, subject, now)
                .flatMap(tombstoned -> {
                    if (!tombstoned) {
                        return identityRepository
                            .findByHash(keyHash)
                            .map(state -> new MergeResponse(MergeResponse.ALREADY_MERGED, subject, false))
                            .defaultIfEmpty(new MergeResponse(MergeResponse.NO_ANONYMOUS_KEY, subject, false));
                    }
                    return rekeyAll(fromUserKey, subject).thenReturn(
                        new MergeResponse(MergeResponse.MERGED, subject, true)
                    );
                })
        );
    }

    private Mono<Void> rekeyAll(String fromUserKey, String toUserKey) {
        return mergeRepository
            .rekeyCommitments(fromUserKey, toUserKey)
            .then(mergeRepository.rekeyBudgetEnvelopes(fromUserKey, toUserKey))
            .then(mergeRepository.rekeyUserCards(fromUserKey, toUserKey))
            .then(mergeRepository.rekeyPreferenceSignals(fromUserKey, toUserKey))
            .then(mergeRepository.rekeyUsageEvents(fromUserKey, toUserKey))
            .then();
    }
}
