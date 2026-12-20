package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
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

/**
 * The Gradle-callable import trigger: {@code .\gradlew.bat bootRun --args='--mfg.import.dir=<dir>'}.
 *
 * <p>The bean exists only when {@value #DIRECTORY_PROPERTY} is set, so a normal start imports nothing. It adds no
 * import behaviour of its own — it reads {@code offers.csv} through the same {@link CsvOfferSourceAdapter} and writes
 * through the same {@link OfferImportService#importOffers} the admin endpoint uses, after importing the branch
 * registry from the same directory. Besides the admin endpoint and this CLI runner, the hourly
 * {@code OfferLifecycleScheduler} can also ingest a file-drop CSV through {@code OfferIngestionService}.
 *
 * <p>The context is closed with an explicit exit code once the run finishes: exit 0 when the run imported or withdrew
 * at least one offer, exit 1 when it changed nothing or the import itself failed. A rejected row is a data-quality
 * signal counted in the report, not a failed run — the shipped seed rejects exactly one row on purpose. Without the
 * explicit exit, {@code bootRun} would keep the web server alive after the import and a caller could not tell success
 * from a hung process.
 */
@Component
@ConditionalOnProperty(name = OfferImportRunner.DIRECTORY_PROPERTY)
public class OfferImportRunner implements ApplicationRunner {

    /** Directory holding {@code offers.csv}, {@code branches.csv}, {@code card-products.csv} and the programmes file. */
    public static final String DIRECTORY_PROPERTY = "mfg.import.dir";

    private static final Logger LOG = LoggerFactory.getLogger(OfferImportRunner.class);

    private final BranchRegistryImportService branchRegistryImportService;
    private final OfferImportService offerImportService;
    private final ApplicationContext applicationContext;
    private final Environment environment;

    public OfferImportRunner(
        BranchRegistryImportService branchRegistryImportService,
        OfferImportService offerImportService,
        ApplicationContext applicationContext,
        Environment environment
    ) {
        this.branchRegistryImportService = branchRegistryImportService;
        this.offerImportService = offerImportService;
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
        ImportReport report;
        try {
            report = branchRegistryImportService
                .importRegistry(directory)
                .then(offerImportService.importOffers(new CsvOfferSourceAdapter(directory.resolve("offers.csv"))))
                .block();
        } catch (RuntimeException ex) {
            LOG.error("offer import: failed for directory {}", directory, ex);
            terminate(1);
            return;
        }
        if (report == null) {
            LOG.error("offer import: no report produced for directory {}", directory);
            terminate(1);
            return;
        }
        LOG.info(
            "offer import: rowsRead={} created={} updated={} rejected={} withdrawnByTier={}",
            report.rowsRead(),
            report.created(),
            report.updated(),
            report.rejected(),
            report.withdrawnByTier()
        );
        LOG.info("offer import: warnings={}", report.warnings());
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

    /**
     * Closes the application context with {@code exitCode}, ending a {@code bootRun} invocation. Overridden in tests,
     * which must not terminate their own JVM.
     */
    protected void terminate(int exitCode) {
        System.exit(SpringApplication.exit(applicationContext, () -> exitCode));
    }
}
