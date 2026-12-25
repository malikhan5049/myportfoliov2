package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.importer.SaleSeasonCsvFormatException;
import com.okta.developer.mfg.service.importer.SaleSeasonImportReport;
import com.okta.developer.mfg.service.importer.SaleSeasonImportService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * The admin-only sale-season import endpoint: {@code POST /api/admin/sale-seasons/import} with a multipart part
 * named {@code file}, answering 200 with the {@link SaleSeasonImportReport} the run produced.
 *
 * <p>Authentication and authorisation are not configured here: {@code /api/admin/**} already requires the ADMIN
 * authority in {@code SecurityConfiguration}, ahead of the {@code /api/**} catch-all, so an anonymous request is a
 * 401 and an authenticated non-admin a 403 before this method runs.
 *
 * <p>The upload is not parsed here. It is spooled to a temporary file and handed to the same
 * {@link SaleSeasonImportService} the runner uses. The temporary file is deleted on success, on failure and on
 * cancellation, and a file whose header row is not the sale-season contract is a 400 rather than a 500: the cause
 * is the upload, not the server.
 */
@RestController
public class AdminSaleSeasonImportResource {

    private static final Logger log = LoggerFactory.getLogger(AdminSaleSeasonImportResource.class);

    private static final String FILE_PART = "file";

    private final SaleSeasonImportService saleSeasonImportService;

    public AdminSaleSeasonImportResource(SaleSeasonImportService saleSeasonImportService) {
        this.saleSeasonImportService = saleSeasonImportService;
    }

    @PostMapping(path = "/api/admin/sale-seasons/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.OK)
    public Mono<SaleSeasonImportReport> importSeasons(@RequestPart(FILE_PART) FilePart file) {
        return createTemporaryFile().flatMap(path ->
            file
                .transferTo(path)
                .then(
                    Mono.defer(() -> saleSeasonImportService.importSeasons(path))
                        // The importer reads the spooled file synchronously; keeping that off the event loop is the
                        // same choice the offer upload and the import service make.
                        .subscribeOn(Schedulers.boundedElastic())
                )
                .doFinally(signal -> deleteQuietly(path))
                .onErrorMap(SaleSeasonCsvFormatException.class, cause ->
                    new ResponseStatusException(HttpStatus.BAD_REQUEST, cause.getMessage(), cause)
                )
        );
    }

    private static Mono<Path> createTemporaryFile() {
        return Mono.fromCallable(() -> Files.createTempFile("mfg-sale-seasons-", ".csv")).subscribeOn(Schedulers.boundedElastic());
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("could not delete temporary import file {}", path, e);
        }
    }
}
