package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import reactor.core.publisher.Mono;

class OfferImportRunnerTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withBean(BranchRegistryImportService.class, () -> mock(BranchRegistryImportService.class))
        .withBean(OfferImportService.class, () -> mock(OfferImportService.class))
        .withUserConfiguration(OfferImportRunner.class);

    @Test
    void no_bean_when_the_property_is_absent() {
        runner.run(context -> assertThat(context).doesNotHaveBean(OfferImportRunner.class));
    }

    @Test
    void a_bean_when_the_property_names_a_directory() {
        runner
            .withPropertyValues("mfg.import.dir=src/main/resources/seed")
            .run(context -> assertThat(context).hasSingleBean(OfferImportRunner.class));
    }

    @Test
    void a_run_that_imported_offers_exits_zero_even_with_a_rejected_row() {
        BranchRegistryImportService registryImport = mock(BranchRegistryImportService.class);
        OfferImportService offerImport = mock(OfferImportService.class);
        when(registryImport.importRegistry(any(Path.class))).thenReturn(Mono.empty());
        ImportReport report = new ImportReport(56, 55, 0, Map.of(), 1, List.of(), Map.of());
        when(offerImport.importOffers(any(SourceAdapter.class))).thenReturn(Mono.just(report));

        RecordingRunner runner = new RecordingRunner(registryImport, offerImport);

        runner.run(mock(ApplicationArguments.class));

        verify(registryImport).importRegistry(Path.of("src/main/resources/seed"));
        ArgumentCaptor<SourceAdapter> adapter = ArgumentCaptor.forClass(SourceAdapter.class);
        verify(offerImport).importOffers(adapter.capture());
        assertThat(adapter.getValue()).isInstanceOf(CsvOfferSourceAdapter.class);
        assertThat(runner.exitCodes).containsExactly(0);
    }

    @Test
    void a_run_that_imported_nothing_exits_one() {
        BranchRegistryImportService registryImport = mock(BranchRegistryImportService.class);
        OfferImportService offerImport = mock(OfferImportService.class);
        when(registryImport.importRegistry(any(Path.class))).thenReturn(Mono.empty());
        ImportReport report = new ImportReport(56, 0, 0, Map.of(), 56, List.of(), Map.of());
        when(offerImport.importOffers(any(SourceAdapter.class))).thenReturn(Mono.just(report));

        RecordingRunner runner = new RecordingRunner(registryImport, offerImport);

        runner.run(mock(ApplicationArguments.class));

        assertThat(runner.exitCodes).containsExactly(1);
    }

    @Test
    void withdrawalOnlyRunExitsZero() {
        BranchRegistryImportService registryImport = mock(BranchRegistryImportService.class);
        OfferImportService offerImport = mock(OfferImportService.class);
        when(registryImport.importRegistry(any(Path.class))).thenReturn(Mono.empty());
        ImportReport report = new ImportReport(56, 0, 0, Map.of(SourceTier.SEED, 2), 0, List.of(), Map.of());
        when(offerImport.importOffers(any(SourceAdapter.class))).thenReturn(Mono.just(report));

        RecordingRunner runner = new RecordingRunner(registryImport, offerImport);

        runner.run(mock(ApplicationArguments.class));

        assertThat(runner.exitCodes).containsExactly(0);
    }

    /** Captures the exit code instead of closing the context and killing the test JVM. */
    private static final class RecordingRunner extends OfferImportRunner {

        private final List<Integer> exitCodes = new ArrayList<>();

        private RecordingRunner(BranchRegistryImportService registryImport, OfferImportService offerImport) {
            super(
                registryImport,
                offerImport,
                mock(ApplicationContext.class),
                new MockEnvironment().withProperty(DIRECTORY_PROPERTY, "src/main/resources/seed")
            );
        }

        @Override
        protected void terminate(int exitCode) {
            exitCodes.add(exitCode);
        }
    }
}
