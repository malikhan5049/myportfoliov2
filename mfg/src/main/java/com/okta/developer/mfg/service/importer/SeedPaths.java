package com.okta.developer.mfg.service.importer;

import java.nio.file.Path;

/**
 * Locations of the curated CSV dataset shipped with the application. Gradle runs tests from the module directory,
 * so {@link #DIR} is relative to the `mfg` module root.
 */
public final class SeedPaths {

    public static final Path DIR = Path.of("src/main/resources/seed");

    private SeedPaths() {}
}
