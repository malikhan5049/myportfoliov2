package com.okta.developer.mfg;

import static com.tngtech.archunit.base.DescribedPredicate.alwaysTrue;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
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
        .ignoreDependency(alwaysTrue(), belongToAnyOf(
            com.okta.developer.mfg.config.Constants.class,
            com.okta.developer.mfg.config.ApplicationProperties.class,
            com.okta.developer.mfg.config.IdentityProperties.class,
            com.okta.developer.mfg.config.MeteringProperties.class,
            com.okta.developer.mfg.config.MfgFeatureProperties.class,
            com.okta.developer.mfg.config.NearbyProperties.class,
            com.okta.developer.mfg.config.OfferLifecycleProperties.class,
            com.okta.developer.mfg.config.OfferSearchProperties.class,
            com.okta.developer.mfg.config.SearchIntentProperties.class,
            com.okta.developer.mfg.config.OfferSourcesProperties.class,
            com.okta.developer.mfg.config.PublicRateLimitProperties.class,
            com.okta.developer.mfg.config.SecurityConfiguration.class
        ));

    @ArchTest
    static final ArchRule discoverySearchDoesNotDependOnLifecycle = noClasses()
        .that()
        .resideInAPackage("..service.search..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("..service.lifecycle..");

    @ArchTest
    static final ArchRule servicesDoNotDependOnWebRest = noClasses()
        .that()
        .resideInAPackage("..service..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("..web.rest..");

    @ArchTest
    static final ArchRule repositoriesDoNotDependOnServices = noClasses()
        .that()
        .resideInAPackage("..repository..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("..service..");
}
