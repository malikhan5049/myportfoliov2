package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Second-generation dedupe fingerprint. Unlike {@link OfferDedupeKey}, which drops the title whenever a promo code or
 * benefit type is present, v2 always covers the full identity of an offer: both titles, the validity window, the
 * weekly schedule, eligibility fingerprint and eligibility text, alongside merchant, channel, market placement,
 * benefit and promo code.
 *
 * <p>The key is the lowercase SHA-256 hex of {@code name=value} pairs separated by the same unit separator
 * {@link OfferDedupeKey} uses. Every field is normalized to a canonical string before hashing: absent fields and
 * blank values become {@code ""}, titles are lowercased with punctuation collapsed to single spaces, benefit values
 * drop trailing zeros, and market/country/city/codes follow the same normalization as v1. The brand key is carried
 * in {@link Inputs} so a later task can populate it without changing the record shape; it is normalized to an empty
 * string when absent.
 */
public final class OfferDedupeKeyV2 {

    private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final char FIELD_SEPARATOR = '\u001F';

    private OfferDedupeKeyV2() {}

    public record Inputs(
        String merchantSlug,
        String merchantNameEn,
        String brandKey,
        OfferChannel channel,
        String marketScope,
        String countryCode,
        String cityKey,
        String titleEn,
        String titleAr,
        OfferBenefitType benefitType,
        BigDecimal benefitValue,
        String promoCode,
        LocalDate validFrom,
        LocalDate validTo,
        String daysOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        EligibilityKind eligibilityKind,
        String cardFingerprint,
        String programmeKey,
        String eligibilityTextEn,
        String eligibilityTextAr
    ) {}

    public static String compute(Inputs inputs) {
        StringBuilder canonical = new StringBuilder();
        append(canonical, "merchant", normalizeLower(inputs.merchantSlug()));
        append(canonical, "merchantName", normalizeText(inputs.merchantNameEn()));
        append(canonical, "brand", normalizeLower(inputs.brandKey()));
        append(canonical, "channel", inputs.channel() == null ? "" : inputs.channel().name());
        append(canonical, "market", OfferDedupeKey.normalizeMarketScope(inputs.marketScope()));
        append(canonical, "country", nullToEmpty(OfferDedupeKey.normalizeCountryCode(inputs.countryCode())));
        append(canonical, "city", normalizeUpper(inputs.cityKey()));
        append(canonical, "titleEn", normalizeText(inputs.titleEn()));
        append(canonical, "titleAr", normalizeText(inputs.titleAr()));
        append(canonical, "benefitType", inputs.benefitType() == null ? "" : inputs.benefitType().name());
        append(canonical, "benefitValue", normalizeBenefitValue(inputs.benefitValue()));
        append(canonical, "promo", normalizeUpper(inputs.promoCode()));
        append(canonical, "validFrom", inputs.validFrom() == null ? "" : inputs.validFrom().toString());
        append(canonical, "validTo", inputs.validTo() == null ? "" : inputs.validTo().toString());
        append(canonical, "daysOfWeek", normalizeLower(inputs.daysOfWeek()));
        append(canonical, "startTime", inputs.startTime() == null ? "" : inputs.startTime().toString());
        append(canonical, "endTime", inputs.endTime() == null ? "" : inputs.endTime().toString());
        append(canonical, "eligibilityKind", inputs.eligibilityKind() == null ? "" : inputs.eligibilityKind().name());
        append(canonical, "cardFingerprint", normalizeLower(inputs.cardFingerprint()));
        append(canonical, "programmeKey", normalizeLower(inputs.programmeKey()));
        append(canonical, "eligibilityTextEn", normalizeText(inputs.eligibilityTextEn()));
        append(canonical, "eligibilityTextAr", normalizeText(inputs.eligibilityTextAr()));
        return sha256Hex(canonical.toString());
    }

    /**
     * Conservative deterministic key for legacy rows whose original import inputs (brand key, programme key and
     * eligibility texts) cannot be reconstructed from stored children. Hashing the source identity never matches a
     * full import-derived key, so such rows are filled instead of staying stale and can never falsely merge.
     */
    public static String fallbackKey(String sourceId, String offerKey) {
        return sha256Hex("fallback:" + nullToEmpty(sourceId) + ":" + nullToEmpty(offerKey));
    }

    private static String normalizeText(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return NON_ALNUM.matcher(value.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    private static String normalizeLower(String value) {
        return value == null || value.isBlank() ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeUpper(String value) {
        return value == null || value.isBlank() ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeBenefitValue(BigDecimal benefitValue) {
        if (benefitValue == null) {
            return "";
        }
        return benefitValue.stripTrailingZeros().toPlainString();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static void append(StringBuilder canonical, String name, String value) {
        canonical.append(name).append('=').append(value).append(FIELD_SEPARATOR);
    }

    private static String sha256Hex(String canonical) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", e);
        }
    }
}
