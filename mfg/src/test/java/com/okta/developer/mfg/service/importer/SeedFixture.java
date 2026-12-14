package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import reactor.core.publisher.Mono;

/**
 * Imports the shipped seed dataset so every integration test starts from the same registry and the same 55
 * accepted offers.
 *
 * <p>The two-argument form deliberately re-imports on every call instead of short-circuiting on a static flag.
 * The Testcontainer is shared by every IT in a run, and other classes are destructive with it - one deletes every
 * offer in {@code @BeforeEach}, another retires every ACTIVE offer - so a once-per-JVM flag would make this
 * class's counts depend on test execution order. The import is an upsert, so repeating it changes nothing.
 */
public final class SeedFixture {

    private static final AtomicBoolean REGISTRY_IMPORTED = new AtomicBoolean();

    private SeedFixture() {}

    /** Registry only. Kept for callers that do not need offers; a second call in the same JVM is a no-op. */
    public static Mono<Void> ensureImported(BranchRegistryImportService registry) {
        if (REGISTRY_IMPORTED.get()) {
            return Mono.empty();
        }
        return registry.importRegistry(SeedPaths.DIR).doOnSuccess(report -> REGISTRY_IMPORTED.set(true)).then();
    }

    /** Registry and offers, re-imported on every call - see the class comment for why the flag cannot apply. */
    public static Mono<Void> ensureImported(BranchRegistryImportService registry, OfferImportService offers) {
        Path offersCsv = SeedPaths.DIR.resolve("offers.csv");
        return registry
            .importRegistry(SeedPaths.DIR)
            .then(offers.importOffers(new CsvOfferSourceAdapter(offersCsv)))
            .then();
    }
}
