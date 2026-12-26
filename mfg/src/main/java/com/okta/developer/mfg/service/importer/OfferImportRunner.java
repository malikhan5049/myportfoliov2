package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * The Gradle-callable import trigger: {@code .\gradlew.bat bootRun --args='--mfg.import.dir=<dir>'}.
 *
 * <p>The bean exists only when {@value #DIRECTORY_PROPERTY} is set, so a normal start imports nothing. It adds no
 * import behaviour of its own — it reads {@code offers.csv} through the same {@link CsvOfferSourceAdapter} and writes
 * through the same {@link OfferImportService#importOffers} the admin endpoint uses, after importing the branch
 * registry from the same directory. When the directory also holds {@code sale-seasons.csv}, the sale seasons are
 * imported through {@link SaleSeasonImportService#importSeasons} after the offers, under the same lock and report
 * rules. Besides the admin endpoints and this CLI runner, the hourly {@code OfferLifecycleScheduler} can also
 * ingest a file-drop CSV through {@code OfferIngestionService}.
 *
 * <p>The context is closed with an explicit exit code once the run finishes: exit 0 when the run imported or withdrew
 * at least one offer, exit 1 when it changed nothing or the import itself failed (offers or sale seasons alike). The
 * exit code stays based on the offers changed; a sale-season report is logged, warnings included, but never changes
 * the exit code by itself. A rejected row is a data-quality signal counted in the report, not a failed run - the
 * shipped seed rejects exactly one row on purpose. Without the explicit exit, {@code bootRun} would keep the web
 * server alive after the import and a caller could not tell success from a hung process.
 */
@Component
@ConditionalOnProperty(name = OfferImportRunner.DIRECTORY_PROPERTY)
public class OfferImportRunner implements ApplicationRunner {

    /** Directory holding {@code offers.csv}, {@code branches.csv}, {@code card-products.csv} and the programmes file. */
    public static final String DIRECTORY_PROPERTY = "mfg.import.dir";

    private static final String SALE_SEASONS_FILE = "sale-seasons.csv";

    private static final Logger LOG = LoggerFactory.getLogger(OfferImportRunner.class);

    private final BranchRegistryImportService branchRegistryImportService;
    private final OfferImportService offerImportService;
    private final SaleSeasonImportService saleSeasonImportService;
    private final ApplicationContext applicationContext;
    private final Environment environment;

    public OfferImportRunner(
        BranchRegistryImportService branchRegistryImportService,
        OfferImportService offerImportService,
        SaleSeasonImportService saleSeasonImportService,
        ApplicationContext applicationContext,
        Environment environment
    ) {
        this.branchRegistryImportService = branchRegistryImportService;
        this.offerImportService = offerImportService;
        this.saleSeasonImportService = saleSeasonImportService;
        this.applicationContext = applicationContext;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        String configuredDirectory = environment.getProperty(DIRECTORY_PROPERTY);
        if (configuredDirectory == null || configuredDirectory.isBlank()) {
            return;
        }
        Path directory = Path.of(configuredDirectory);
        Path saleSeasonsFile = directory.resolve(SALE_SEASONS_FILE);
        ImportOutcome outcome;
        try {
            outcome = branchRegistryImportService
                .importRegistry(directory)
                .then(offerImportService.importOffers(new CsvOfferSourceAdapter(directory.resolve("offers.csv"))))
                .flatMap(offerReport -> {
                    if (!Files.exists(saleSeasonsFile)) {
                        return Mono.just(new ImportOutcome(offerReport, null));
                    }
                    return saleSeasonImportService
                        .importSeasons(saleSeasonsFile)
                        .map(seasonReport -> new ImportOutcome(offerReport, seasonReport));
                })
                .block();
        } catch (RuntimeException ex) {
            LOG.error("import run: failed for directory {}", directory, ex);
            terminate(1);
            return;
        }
        if (outcome == null || outcome.offers() == null) {
            LOG.error("import run: no offer report produced for directory {}", directory);
            terminate(1);
            return;
        }
        ImportReport report = outcome.offers();
        LOG.info(
            "offer import: rowsRead={} created={} updated={} rejected={} withdrawnByTier={}",
            report.rowsRead(),
            report.created(),
            report.updated(),
            report.rejected(),
            report.withdrawnByTier()
        );
        LOG.info("offer import: warnings={}", report.warnings());
        if (outcome.saleSeasons() != null) {
            SaleSeasonImportReport seasonReport = outcome.saleSeasons();
            LOG.info(
                "sale-season import: rowsRead={} created={} updated={} rejected={}",
                seasonReport.rowsRead(),
                seasonReport.created(),
                seasonReport.updated(),
                seasonReport.rejected()
            );
            LOG.info("sale-season import: warnings={}", seasonReport.warnings());
        }
        // A rejected row is a data-quality signal, not a failed run: the shipped seed rejects exactly one row on
        // purpose and must not fail the command. Changing nothing at all is the failure.
        boolean changed =
            report.created() + report.updated() > 0 ||
            report
                .withdrawnByTier()
                .values()
                .stream()
                .anyMatch(count -> count != null && count > 0);
        terminate(changed ? 0 : 1);
    }

    private record ImportOutcome(ImportReport offers, SaleSeasonImportReport saleSeasons) {}

    /**
     * Closes the application context with {@code exitCode}, ending a {@code bootRun} invocation. Overridden in tests,
     * which must not terminate their own JVM.
     */
    protected void terminate(int exitCode) {
        System.exit(SpringApplication.exit(applicationContext, () -> exitCode));
    }
}
