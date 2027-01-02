package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.repository.EligibilityRuleRepository;
import com.okta.developer.mfg.repository.LifecycleLockRepository;
import com.okta.developer.mfg.repository.OfferLifecycleRepository;
import com.okta.developer.mfg.repository.OfferRepository;
import com.okta.developer.mfg.repository.ReferenceDataRepository;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/**
 * The key index is what translates an in-file {@code card_key} or {@code programme_key} to a reference row, so an
 * empty index rejects every keyed row. These tests pin the source of the index: a missing {@code mfg.import.dir}
 * must fall back to the CSV files packaged on the classpath, never to an empty list.
 */
class ReferenceKeyIndexTest {

    private static final String SHIPPED_PROGRAMME_NAME = "the ENTERTAINER - Saudi Arabia";

    @TempDir
    Path emptyDirectory;

    @Test
    void fails_loudly_when_a_configured_directory_lacks_the_reference_files() {
        assertThatThrownBy(() -> ReferenceKeyIndex.load(emptyDirectory))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("card-products.csv")
            .hasMessageContaining(emptyDirectory.toString())
            .hasMessageContaining("classpath:seed/card-products.csv");
    }

    @Test
    void loads_the_shipped_key_index_from_the_classpath_when_the_directory_does_not_exist() {
        ReferenceKeyIndex fromClasspath = ReferenceKeyIndex.load(Path.of("does-not-exist"));
        assertThat(fromClasspath.cards()).hasSize(12);
        assertThat(fromClasspath.programmes()).hasSize(2);

        ReferenceKeyIndex fromDirectory = ReferenceKeyIndex.load(SeedPaths.DIR);
        assertThat(fromClasspath.cards()).isEqualTo(fromDirectory.cards());
        assertThat(fromClasspath.programmes()).isEqualTo(fromDirectory.programmes());
    }

    @Test
    void accepts_a_programme_row_when_the_reference_directory_does_not_exist() {
        OfferDraft draft = aShippedProgrammeDraft();
        assertThat(draft.programmeKey()).isEqualTo("entertainer-ksa");

        ReferenceDataRepository reference = mock(ReferenceDataRepository.class);
        when(reference.findProgrammeIdByName(SHIPPED_PROGRAMME_NAME)).thenReturn(Mono.just(42L));
        var resolved = serviceWithMissingDirectory(reference)
            .resolve(draft, ReferenceKeyIndex.load(Path.of("does-not-exist")))
            .block();

        assertThat(resolved).isNotNull();
        assertThat(resolved.reasons()).isEmpty();
        assertThat(resolved.programmeId()).isEqualTo(42L);
        verify(reference).findProgrammeIdByName(SHIPPED_PROGRAMME_NAME);
    }

    private static OfferDraft aShippedProgrammeDraft() {
        return new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"))
            .fetch()
            .filter(row -> row instanceof SourceRow.Valid valid && valid.draft().eligibilityKind() == EligibilityKind.PROGRAMME)
            .map(row -> ((SourceRow.Valid) row).draft())
            .next()
            .block();
    }

    private static OfferImportService serviceWithMissingDirectory(ReferenceDataRepository reference) {
        return new OfferImportService(
            mock(BranchRegistryService.class),
            CityRegistry.load(),
            reference,
            mock(OfferRepository.class),
            mock(EligibilityRuleRepository.class),
            mock(LifecycleLockRepository.class),
            mock(OfferLifecycleRepository.class),
            mock(OfferTaxonomyService.class),
            mock(com.okta.developer.mfg.service.matching.OfferMatchTermService.class),
            new MfgFeatureProperties(null, null, null),
            mock(R2dbcEntityTemplate.class),
            mock(TransactionalOperator.class),
            "does-not-exist"
        );
    }
}
