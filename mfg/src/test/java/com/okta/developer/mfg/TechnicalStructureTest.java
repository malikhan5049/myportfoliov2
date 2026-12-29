package com.okta.developer.mfg;

import static com.tngtech.archunit.base.DescribedPredicate.alwaysTrue;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packagesOf = MfgApp.class, importOptions = DoNotIncludeTests.class)
class TechnicalStructureTest {

    // prettier-ignore
    @ArchTest
    static final ArchRule respectsTechnicalArchitectureLayers = layeredArchitecture()
        .consideringAllDependencies()
        .layer("Config").definedBy("..config..")
        .layer("Web").definedBy("..web..")
        .optionalLayer("Service").definedBy("..service..")
        .layer("Security").definedBy("..security..")
        .optionalLayer("Persistence").definedBy("..repository..")
        .layer("Domain").definedBy("..domain..")

        .whereLayer("Config").mayNotBeAccessedByAnyLayer()
        .whereLayer("Web").mayOnlyBeAccessedByLayers("Config")
        .whereLayer("Service").mayOnlyBeAccessedByLayers("Web", "Config")
        .whereLayer("Security").mayOnlyBeAccessedByLayers("Config", "Service", "Web")
        .whereLayer("Persistence").mayOnlyBeAccessedByLayers("Service", "Security", "Web", "Config")
        .whereLayer("Domain").mayOnlyBeAccessedByLayers("Persistence", "Service", "Security", "Web", "Config")

        .ignoreDependency(belongToAnyOf(MfgApp.class), alwaysTrue())
        // Nearby business matching derives internal branch places in the repository SQL query and normalises their
        // name/website host with the shared BrandNormalizer utility; this one stateless helper is the only Service
        // type the Persistence layer may touch, and no repository calls a Spring service.
        .ignoreDependency(
            belongToAnyOf(com.okta.developer.mfg.repository.NearbyBusinessRepository.class),
            belongToAnyOf(com.okta.developer.mfg.service.matching.BrandNormalizer.class)
        )
        .ignoreDependency(alwaysTrue(), belongToAnyOf(
            com.okta.developer.mfg.config.Constants.class,
            com.okta.developer.mfg.config.ApplicationProperties.class,
            com.okta.developer.mfg.config.IdentityProperties.class,
            com.okta.developer.mfg.config.MeteringProperties.class,
            com.okta.developer.mfg.config.MfgFeatureProperties.class,
            com.okta.developer.mfg.config.NearbyProperties.class,
            com.okta.developer.mfg.config.OfferLifecycleProperties.class,
            com.okta.developer.mfg.config.OfferSourcesProperties.class,
            com.okta.developer.mfg.config.PublicRateLimitProperties.class,
            com.okta.developer.mfg.config.SecurityConfiguration.class
        ));
}
