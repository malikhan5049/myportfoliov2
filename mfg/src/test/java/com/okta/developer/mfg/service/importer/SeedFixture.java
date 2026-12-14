package com.okta.developer.mfg.service.importer;

import java.util.concurrent.atomic.AtomicBoolean;
import reactor.core.publisher.Mono;

/**
 * Imports the shipped seed dataset once per JVM so every integration test starts from the same registry without
 * paying for the import each time. The static flag makes a second call from another test class a no-op; the offer
 * leg of the seed is appended here when the offer importer lands.
 */
public final class SeedFixture {

    private static final AtomicBoolean IMPORTED = new AtomicBoolean();

    private SeedFixture() {}

    public static Mono<Void> ensureImported(BranchRegistryImportService registry) {
        if (IMPORTED.get()) {
            return Mono.empty();
        }
        return registry.importRegistry(SeedPaths.DIR).doOnSuccess(report -> IMPORTED.set(true)).then();
    }
}
