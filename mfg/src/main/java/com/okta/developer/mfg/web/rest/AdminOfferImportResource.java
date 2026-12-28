package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.importer.ImportReport;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import com.okta.developer.mfg.service.importer.csv.OfferCsvFormatException;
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
 * The admin-only offer import endpoint: {@code POST /api/admin/offers/import} with a multipart part named
 * {@code file}, answering 200 with the {@link ImportReport} the run produced.
 *
 * <p>Authentication and authorisation are not configured here: {@code /api/admin/**} already requires the ADMIN
 * authority in {@code SecurityConfiguration}, ahead of the {@code /api/**} catch-all, so an anonymous request is a
 * 401 and an authenticated non-admin a 403 before this method runs.
 *
 * <p>The upload is not parsed here. It is spooled to a temporary file and handed to the same
 * {@link CsvOfferSourceAdapter} and {@link OfferImportService} the runner uses, so one file is read by one parser
 * and imported by one service - a second implementation would be a second set of rejections to keep in step. The
 * temporary file is deleted on success, on failure and on cancellation, and a file whose header row is not the
 * offer contract is a 400 rather than a 500: the cause is the upload, not the server.
 */
@RestController
public class AdminOfferImportResource {

    private static final Logger log = LoggerFactory.getLogger(AdminOfferImportResource.class);

    private static final String FILE_PART = "file";

    private final OfferImportService offerImportService;

    public AdminOfferImportResource(OfferImportService offerImportService) {
        this.offerImportService = offerImportService;
    }

    @PostMapping(path = "/api/admin/offers/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.OK)
    public Mono<ImportReport> importOffers(@RequestPart(FILE_PART) FilePart file) {
        return createTemporaryFile().flatMap(path ->
            file
                .transferTo(path)
                .then(
                    Mono.defer(() -> offerImportService.importOffers(new CsvOfferSourceAdapter(path, "ADMIN_UPLOAD")))
                        // The adapter reads the spooled file synchronously; keeping that off the event loop is the
                        // same choice the import service makes for its reference-data reads. Admin uploads form
                        // their own source identity so they update their own offers rather than the seed's.
                        .subscribeOn(Schedulers.boundedElastic())
                )
                .doFinally(signal -> deleteQuietly(path))
                .onErrorMap(OfferCsvFormatException.class, cause ->
                    new ResponseStatusException(HttpStatus.BAD_REQUEST, cause.getMessage(), cause)
                )
        );
    }

    private static Mono<Path> createTemporaryFile() {
        return Mono.fromCallable(() -> Files.createTempFile("mfg-offers-", ".csv")).subscribeOn(Schedulers.boundedElastic());
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("could not delete temporary import file {}", path, e);
        }
    }
}
