package com.okta.developer.mfg.service.matching;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Refreshes the bundled reference data: brand registry import followed by city boundary load. Each step is
 * isolated - an error is logged and reported as zero rows so a reference refresh never fails the lifecycle pass.
 */
@Service
public class ReferenceDataMaintenanceService {

    private static final Logger LOG = LoggerFactory.getLogger(ReferenceDataMaintenanceService.class);

    private final BrandReferenceImportService brandImport;
    private final CityBoundaryLoader boundaryLoader;

    public ReferenceDataMaintenanceService(BrandReferenceImportService brandImport, CityBoundaryLoader boundaryLoader) {
        this.brandImport = brandImport;
        this.boundaryLoader = boundaryLoader;
    }

    public Mono<ReferenceDataMaintenanceReport> refresh() {
        Mono<BrandReferenceImportReport> brands = Mono
            .defer(brandImport::importBundled)
            .onErrorResume(error -> {
                LOG.warn("reference data: brand import failed", error);
                return Mono.just(new BrandReferenceImportReport(0, 0));
            });
        Mono<Integer> boundaries = Mono
            .defer(boundaryLoader::loadBundled)
            .onErrorResume(error -> {
                LOG.warn("reference data: city boundary load failed", error);
                return Mono.just(0);
            });
        return brands.flatMap(brandReport ->
            boundaries.map(count ->
                new ReferenceDataMaintenanceReport(brandReport.brands(), brandReport.aliases(), count)
            )
        );
    }
}
