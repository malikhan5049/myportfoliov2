package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import com.okta.developer.mfg.service.matching.BrandReferenceImportService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class OfferDetailResourceIT {

    private static final LocalDateTime VERIFIED_AT = LocalDateTime.now(ZoneOffset.UTC);

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    BranchRegistryImportService registry;

    @Autowired
    OfferImportService offers;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    @Autowired
    BrandReferenceImportService brands;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        SeedFixture.ensureImported(registry, offers).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private Long offerId(String key) {
        return Fixtures.offerId(db, key);
    }

    private Long insertCoreOffer(
        String key,
        Long merchantId,
        Long branchId,
        String titleEn,
        OfferCondition condition,
        BigDecimal price,
        BigDecimal originalPrice,
        String flyerUrl,
        Integer flyerPages
    ) {
        return Fixtures.insertOffer(
            db,
            key,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            titleEn,
            null,
            "Probe summary",
            null,
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            condition,
            price,
            originalPrice,
            "SAR",
            "https://example.test/offers/" + key,
            VERIFIED_AT,
            "HIGH",
            "https://example.test/deep",
            flyerUrl,
            flyerPages,
            merchantId,
            branchId
        );
    }

    @Test
    void anonymous_detail_returns_core_programme_offer_with_branch_and_inline_eligibility() {
        Long roka = offerId("entertainer-ksa-roka-1");
        webTestClient
            .get()
            .uri("/api/public/offers/{id}", roka)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.id")
            .isEqualTo(roka)
            .jsonPath("$.offerKey")
            .isEqualTo("entertainer-ksa-roka-1")
            .jsonPath("$.titleEn")
            .isEqualTo("BUY 1 GET 1 FREE — Main Menu Item")
            .jsonPath("$.category")
            .isEqualTo("DINING")
            .jsonPath("$.channel")
            .isEqualTo("IN_STORE")
            .jsonPath("$.condition")
            .isEqualTo("SERVICE")
            .jsonPath("$.currency")
            .isEqualTo("SAR")
            .jsonPath("$.merchantSlug")
            .isEqualTo("roka")
            .jsonPath("$.merchantNameEn")
            .isEqualTo("ROKA")
            .jsonPath("$.merchantPhone")
            .isEqualTo("+966 92 001 2327")
            .jsonPath("$.sourceUrl")
            .isNotEmpty()
            .jsonPath("$.lastVerifiedAt")
            .isNotEmpty()
            .jsonPath("$.branchCity")
            .isEqualTo("Riyadh")
            .jsonPath("$.branchAddressEn")
            .isNotEmpty()
            .jsonPath("$.branchLatitude")
            .isEqualTo(24.705626)
            .jsonPath("$.branchLongitude")
            .isEqualTo(46.706402)
            .jsonPath("$.eligibility.length()")
            .isEqualTo(1)
            .jsonPath("$.eligibility[0].kind")
            .isEqualTo("PROGRAMME")
            .jsonPath("$.eligibility[0].programmeName")
            .isEqualTo("the ENTERTAINER - Saudi Arabia")
            .jsonPath("$.eligibility[0].textEn")
            .isEqualTo("Requires an ENTERTAINER membership")
            .jsonPath("$.windows.length()")
            .isEqualTo(0)
            .jsonPath("$.categoryPaths.length()")
            .isEqualTo(0)
            .jsonPath("$.categoryTerms.length()")
            .isEqualTo(0)
            .jsonPath("$.offerTypes.length()")
            .isEqualTo(0)
            .jsonPath("$.brandKey")
            .doesNotExist()
            .jsonPath("$.match")
            .doesNotExist()
            .jsonPath("$.anchorType")
            .isEqualTo("NONE")
            .jsonPath("$.distanceMetres")
            .doesNotExist();
    }

    @Test
    void detail_brand_key_is_matching_metadata_and_context_is_ignored_while_matching_flag_is_off() {
        brands.importBundled().block();
        Long brandMerchant = Fixtures.insertMerchant(
            db,
            "detail-flags-off-brand",
            "Detail Flags Off Brand",
            null,
            "GROCERY",
            null,
            null,
            null,
            null
        );
        db.sql("UPDATE merchant SET brand_key = 'lulu' WHERE id = :id").bind("id", brandMerchant).fetch().rowsUpdated().block();
        Fixtures.insertBranch(db, brandMerchant, "Riyadh", null, null, null, 24.7121, 46.6732);
        Long offerMerchant = Fixtures.insertMerchant(
            db,
            "detail-flags-off-offers",
            "Detail Flags Off Offers",
            null,
            "GROCERY",
            null,
            null,
            null,
            null
        );
        Long offer = insertCoreOffer(
            "detail-flags-off-brand-offer",
            offerMerchant,
            null,
            "10% off groceries",
            null,
            null,
            null,
            null,
            null
        );
        db.sql(
            "INSERT INTO offer_brand (offer_id, brand_key, evidence, confidence) VALUES (:offerId, 'lulu', 'TITLE', 0.850)"
        )
            .bind("offerId", offer)
            .fetch()
            .rowsUpdated()
            .block();

        webTestClient
            .get()
            .uri("/api/public/offers/" + offer + "?lat=24.7136&lon=46.6753&radius=10000")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerKey")
            .isEqualTo("detail-flags-off-brand-offer")
            .jsonPath("$.brandKey")
            .isEqualTo("lulu")
            .jsonPath("$.match")
            .doesNotExist()
            .jsonPath("$.anchorType")
            .isEqualTo("NONE")
            .jsonPath("$.distanceMetres")
            .doesNotExist()
            .jsonPath("$.categoryPaths.length()")
            .isEqualTo(0)
            .jsonPath("$.categoryTerms.length()")
            .isEqualTo(0)
            .jsonPath("$.offerTypes.length()")
            .isEqualTo(0);
    }

    @Test
    void anonymous_detail_for_online_core_offer_exposes_stored_window_and_null_branch_fields() {
        Long webook = offerId("seed-webook-riyad-15-off");
        webTestClient
            .get()
            .uri("/api/public/offers/{id}", webook)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerKey")
            .isEqualTo("seed-webook-riyad-15-off")
            .jsonPath("$.channel")
            .isEqualTo("ONLINE")
            .jsonPath("$.category")
            .isEqualTo("ENTERTAINMENT")
            .jsonPath("$.condition")
            .isEqualTo("SERVICE")
            .jsonPath("$.merchantSlug")
            .isEqualTo("webook")
            .jsonPath("$.merchantNameEn")
            .isEqualTo("Webook.com")
            .jsonPath("$.branchId")
            .doesNotExist()
            .jsonPath("$.branchCity")
            .doesNotExist()
            .jsonPath("$.branchLatitude")
            .doesNotExist()
            .jsonPath("$.flyerUrl")
            .doesNotExist()
            .jsonPath("$.eligibility.length()")
            .isEqualTo(1)
            .jsonPath("$.eligibility[0].kind")
            .isEqualTo("CARD")
            .jsonPath("$.eligibility[0].textEn")
            .isEqualTo("Riyad Bank Mastercard credit, debit or prepaid cards issued in KSA")
            .jsonPath("$.windows.length()")
            .isEqualTo(1)
            .jsonPath("$.windows[0].validFrom")
            .doesNotExist()
            .jsonPath("$.windows[0].validTo")
            .isEqualTo("2028-01-01")
            .jsonPath("$.windows[0].timezone")
            .isEqualTo("Asia/Riyadh");
    }

    @Test
    void anonymous_detail_for_grocery_core_offer_exposes_flyer_fields() {
        Long tamimi = offerId("seed-tamimi-markets-weekly-flyer");
        webTestClient
            .get()
            .uri("/api/public/offers/{id}", tamimi)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerKey")
            .isEqualTo("seed-tamimi-markets-weekly-flyer")
            .jsonPath("$.category")
            .isEqualTo("GROCERY")
            .jsonPath("$.channel")
            .isEqualTo("IN_STORE")
            .jsonPath("$.condition")
            .doesNotExist()
            .jsonPath("$.flyerUrl")
            .isEqualTo("https://viewer.tamimimarkets.com/weekly-flyer/")
            .jsonPath("$.flyerPages")
            .isEqualTo(42)
            .jsonPath("$.merchantSlug")
            .isEqualTo("tamimi-markets")
            .jsonPath("$.merchantNameEn")
            .isEqualTo("Tamimi Markets")
            .jsonPath("$.branchId")
            .doesNotExist()
            .jsonPath("$.eligibility.length()")
            .isEqualTo(1)
            .jsonPath("$.eligibility[0].kind")
            .isEqualTo("NONE")
            .jsonPath("$.windows.length()")
            .isEqualTo(0);
    }

    @Test
    void anonymous_detail_exposes_scoped_eligibility_full_merchant_branch_and_window() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Long merchantId = Fixtures.insertMerchant(
            db,
            "detail-probe-merchant",
            "Detail Probe",
            "مقهى تفصيل",
            "DINING",
            "https://example.test/logo.png",
            "https://example.test/site",
            "+966 55 000 0000",
            "https://example.test/app"
        );
        Long branchId = Fixtures.insertBranch(
            db,
            merchantId,
            "Riyadh",
            "10 Probe St",
            "شارع تجربة",
            "24 Hours",
            24.70,
            46.70
        );
        Long offer = Fixtures.insertOffer(
            db,
            "detail-probe-offer",
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "20% off detail probe",
            "خصم تفصيل",
            "Probe summary",
            "ملخص تجربة",
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            OfferCondition.NEW,
            new BigDecimal("55.50"),
            new BigDecimal("100.00"),
            "SAR",
            "https://example.test/offers/detail-probe-offer",
            VERIFIED_AT,
            "HIGH",
            "https://example.test/deep",
            "https://example.test/flyer",
            12,
            merchantId,
            branchId
        );
        Fixtures.insertRule(
            db,
            offer,
            EligibilityKind.CARD,
            null,
            "Riyad Bank",
            "Mastercard|Visa",
            "credit|prepaid",
            null,
            "Needs eligible card",
            "يتطلب بطاقة"
        );
        Fixtures.insertWindow(
            db,
            offer,
            today.minusDays(30).atStartOfDay(),
            today.plusDays(30).atStartOfDay(),
            "MON,TUE",
            LocalTime.of(9, 0),
            LocalTime.of(12, 0),
            "Asia/Riyadh"
        );

        webTestClient
            .get()
            .uri("/api/public/offers/{id}", offer)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerKey")
            .isEqualTo("detail-probe-offer")
            .jsonPath("$.condition")
            .isEqualTo("NEW")
            .jsonPath("$.price")
            .value(v -> assertThat(new BigDecimal(v.toString())).isEqualByComparingTo("55.50"))
            .jsonPath("$.originalPrice")
            .value(v -> assertThat(new BigDecimal(v.toString())).isEqualByComparingTo("100.00"))
            .jsonPath("$.flyerUrl")
            .isEqualTo("https://example.test/flyer")
            .jsonPath("$.flyerPages")
            .isEqualTo(12)
            .jsonPath("$.deepLink")
            .isEqualTo("https://example.test/deep")
            .jsonPath("$.confidence")
            .isEqualTo("HIGH")
            .jsonPath("$.merchantWebsite")
            .isEqualTo("https://example.test/site")
            .jsonPath("$.merchantPhone")
            .isEqualTo("+966 55 000 0000")
            .jsonPath("$.merchantAppUrl")
            .isEqualTo("https://example.test/app")
            .jsonPath("$.merchantLogoUrl")
            .isEqualTo("https://example.test/logo.png")
            .jsonPath("$.branchCity")
            .isEqualTo("Riyadh")
            .jsonPath("$.branchAddressEn")
            .isEqualTo("10 Probe St")
            .jsonPath("$.branchAddressAr")
            .isEqualTo("شارع تجربة")
            .jsonPath("$.branchHours")
            .isEqualTo("24 Hours")
            .jsonPath("$.branchLatitude")
            .isEqualTo(24.70)
            .jsonPath("$.branchLongitude")
            .isEqualTo(46.70)
            .jsonPath("$.eligibility[0].kind")
            .isEqualTo("CARD")
            .jsonPath("$.eligibility[0].cardIssuer")
            .isEqualTo("Riyad Bank")
            .jsonPath("$.eligibility[0].cardNetwork")
            .isEqualTo("Mastercard|Visa")
            .jsonPath("$.eligibility[0].cardType")
            .isEqualTo("credit|prepaid")
            .jsonPath("$.eligibility[0].textEn")
            .isEqualTo("Needs eligible card")
            .jsonPath("$.eligibility[0].textAr")
            .isEqualTo("يتطلب بطاقة")
            .jsonPath("$.windows[0].validFrom")
            .isEqualTo(today.minusDays(30).toString())
            .jsonPath("$.windows[0].validTo")
            .isEqualTo(today.plusDays(30).toString())
            .jsonPath("$.windows[0].daysOfWeek")
            .isEqualTo("MON,TUE")
            .jsonPath("$.windows[0].startTime")
            .value(v -> assertThat(String.valueOf(v)).startsWith("09:00"))
            .jsonPath("$.windows[0].endTime")
            .value(v -> assertThat(String.valueOf(v)).startsWith("12:00"))
            .jsonPath("$.windows[0].timezone")
            .isEqualTo("Asia/Riyadh");
    }

    @Test
    void non_servable_offers_and_unknown_ids_are_404_and_non_numeric_id_is_400() {
        // BACKGROUND offers are servable under the serving contract.
        Long background = offerId("entertainer-ksa-tgi-fridays-1");
        webTestClient
            .get()
            .uri("/api/public/offers/{id}", background)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerKey")
            .isEqualTo("entertainer-ksa-tgi-fridays-1");
        webTestClient.get().uri("/api/public/offers/999999999").exchange().expectStatus().isNotFound();

        Long merchantId = Fixtures.insertMerchant(db, "detail-404-merchant", "Detail 404", null, "DINING", null, null, null, null);
        Long branchId = Fixtures.insertBranch(db, merchantId, "Riyadh", null, null, null, 24.71, 46.68);
        Long withdrawn = insertCoreOffer("detail-404-withdrawn", merchantId, branchId, "10% off withdrawn", null, null, null, null, null);
        Fixtures.insertRule(db, withdrawn, EligibilityKind.NONE, null, null, null, null, null, null, null);
        db.sql("UPDATE offer SET status = 'WITHDRAWN' WHERE id = :id").bind("id", withdrawn).fetch().rowsUpdated().block();
        webTestClient.get().uri("/api/public/offers/{id}", withdrawn).exchange().expectStatus().isNotFound();

        Long expired = insertCoreOffer("detail-404-expired", merchantId, branchId, "10% off expired", null, null, null, null, null);
        Fixtures.insertRule(db, expired, EligibilityKind.NONE, null, null, null, null, null, null, null);
        Fixtures.insertWindow(db, expired, null, LocalDateTime.now(ZoneOffset.UTC).minusDays(1), null, null, null, "Asia/Riyadh");
        webTestClient.get().uri("/api/public/offers/{id}", expired).exchange().expectStatus().isNotFound();

        Long future = insertCoreOffer("detail-404-future", merchantId, branchId, "10% off future", null, null, null, null, null);
        Fixtures.insertRule(db, future, EligibilityKind.NONE, null, null, null, null, null, null, null);
        Fixtures.insertWindow(
            db,
            future,
            LocalDateTime.now(ZoneOffset.UTC).plusDays(10),
            LocalDateTime.now(ZoneOffset.UTC).plusDays(20),
            null,
            null,
            null,
            "Asia/Riyadh"
        );
        webTestClient.get().uri("/api/public/offers/{id}", future).exchange().expectStatus().isNotFound();

        webTestClient.get().uri("/api/public/offers/not-a-number").exchange().expectStatus().isBadRequest();
    }
}
