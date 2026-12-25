package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import reactor.core.publisher.Mono;

class OfferImportRunnerTest {

    private static final SaleSeasonImportReport SEASON_REPORT = new SaleSeasonImportReport(7, 7, 0, 0, List.of(), Map.of());

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withBean(BranchRegistryImportService.class, () -> mock(BranchRegistryImportService.class))
        .withBean(OfferImportService.class, () -> mock(OfferImportService.class))
        .withBean(SaleSeasonImportService.class, () -> mock(SaleSeasonImportService.class))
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
        SaleSeasonImportService seasonImport = stubbedSeasonImport();
        when(registryImport.importRegistry(any(Path.class))).thenReturn(Mono.empty());
        ImportReport report = new ImportReport(56, 55, 0, Map.of(), 1, List.of(), Map.of());
        when(offerImport.importOffers(any(SourceAdapter.class))).thenReturn(Mono.just(report));

        RecordingRunner runner = new RecordingRunner(registryImport, offerImport, seasonImport, "src/main/resources/seed");

        runner.run(mock(ApplicationArguments.class));

        verify(registryImport).importRegistry(Path.of("src/main/resources/seed"));
        ArgumentCaptor<SourceAdapter> adapter = ArgumentCaptor.forClass(SourceAdapter.class);
        verify(offerImport).importOffers(adapter.capture());
        assertThat(adapter.getValue()).isInstanceOf(CsvOfferSourceAdapter.class);
        verify(seasonImport).importSeasons(Path.of("src/main/resources/seed/sale-seasons.csv"));
        assertThat(runner.exitCodes).containsExactly(0);
    }

    @Test
    void a_run_that_imported_nothing_exits_one() {
        BranchRegistryImportService registryImport = mock(BranchRegistryImportService.class);
        OfferImportService offerImport = mock(OfferImportService.class);
        when(registryImport.importRegistry(any(Path.class))).thenReturn(Mono.empty());
        ImportReport report = new ImportReport(56, 0, 0, Map.of(), 56, List.of(), Map.of());
        when(offerImport.importOffers(any(SourceAdapter.class))).thenReturn(Mono.just(report));

        RecordingRunner runner = new RecordingRunner(registryImport, offerImport, stubbedSeasonImport(), "src/main/resources/seed");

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

        RecordingRunner runner = new RecordingRunner(registryImport, offerImport, stubbedSeasonImport(), "src/main/resources/seed");

        runner.run(mock(ApplicationArguments.class));

        assertThat(runner.exitCodes).containsExactly(0);
    }

    @Test
    void a_run_imports_sale_seasons_when_the_directory_contains_the_file(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("offers.csv"), "header\n", StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("sale-seasons.csv"), "header\n", StandardCharsets.UTF_8);
        BranchRegistryImportService registryImport = mock(BranchRegistryImportService.class);
        OfferImportService offerImport = mock(OfferImportService.class);
        SaleSeasonImportService seasonImport = stubbedSeasonImport();
        when(registryImport.importRegistry(any(Path.class))).thenReturn(Mono.empty());
        ImportReport report = new ImportReport(56, 55, 0, Map.of(), 1, List.of(), Map.of());
        when(offerImport.importOffers(any(SourceAdapter.class))).thenReturn(Mono.just(report));

        RecordingRunner runner = new RecordingRunner(registryImport, offerImport, seasonImport, dir.toString());

        runner.run(mock(ApplicationArguments.class));

        verify(seasonImport).importSeasons(dir.resolve("sale-seasons.csv"));
        assertThat(runner.exitCodes).containsExactly(0);
    }

    @Test
    void a_run_skips_sale_seasons_when_the_file_is_absent(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("offers.csv"), "header\n", StandardCharsets.UTF_8);
        BranchRegistryImportService registryImport = mock(BranchRegistryImportService.class);
        OfferImportService offerImport = mock(OfferImportService.class);
        SaleSeasonImportService seasonImport = stubbedSeasonImport();
        when(registryImport.importRegistry(any(Path.class))).thenReturn(Mono.empty());
        ImportReport report = new ImportReport(56, 55, 0, Map.of(), 1, List.of(), Map.of());
        when(offerImport.importOffers(any(SourceAdapter.class))).thenReturn(Mono.just(report));

        RecordingRunner runner = new RecordingRunner(registryImport, offerImport, seasonImport, dir.toString());

        runner.run(mock(ApplicationArguments.class));

        verify(seasonImport, never()).importSeasons(any(Path.class));
        assertThat(runner.exitCodes).containsExactly(0);
    }

    private static SaleSeasonImportService stubbedSeasonImport() {
        SaleSeasonImportService seasonImport = mock(SaleSeasonImportService.class);
        when(seasonImport.importSeasons(any(Path.class))).thenReturn(Mono.just(SEASON_REPORT));
        return seasonImport;
    }

    /** Captures the exit code instead of closing the context and killing the test JVM. */
    private static final class RecordingRunner extends OfferImportRunner {

        private final List<Integer> exitCodes = new ArrayList<>();

        private RecordingRunner(
            BranchRegistryImportService registryImport,
            OfferImportService offerImport,
            SaleSeasonImportService seasonImport,
            String directory
        ) {
            super(
                registryImport,
                offerImport,
                seasonImport,
                mock(ApplicationContext.class),
                new MockEnvironment().withProperty(DIRECTORY_PROPERTY, directory)
            );
        }

        @Override
        protected void terminate(int exitCode) {
            exitCodes.add(exitCode);
        }
    }
}
