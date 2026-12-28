package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Computes the deterministic SHA-256 fingerprint used at serving time to collapse the same deal published by
 * several sources. The hash is lowercase hex (64 characters) over normalized merchant, channel, market placement,
 * structured benefit/code and - only when the row has neither a promo code nor a benefit type - a normalized
 * English title, so free-text rows still dedupe against each other without false matches on described deals.
 *
 * <p>Returns {@code null} when the row lacks enough identity to be safely grouped: no merchant slug, or no offer
 * signal at all (no promo code, no benefit type and no title).
 */
public final class OfferDedupeKey {

    private static final String DEFAULT_MARKET_SCOPE = "GLOBAL";
    private static final Set<String> MARKET_SCOPES = Set.of("COUNTRY", "GCC", "GLOBAL");
    private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final char FIELD_SEPARATOR = '\u001F';

    private OfferDedupeKey() {}

    public static String compute(
        String merchantSlug,
        OfferChannel channel,
        String marketScope,
        String countryCode,
        String cityKey,
        OfferBenefitType benefitType,
        BigDecimal benefitValue,
        String promoCode,
        String titleEn
    ) {
        if (merchantSlug == null || merchantSlug.isBlank()) {
            return null;
        }
        String promo = normalizePromoCode(promoCode);
        String title = normalizeTitle(titleEn);
        if (promo == null && benefitType == null && title == null) {
            return null;
        }
        StringBuilder canonical = new StringBuilder();
        append(canonical, "merchant", merchantSlug.trim().toLowerCase(Locale.ROOT));
        append(canonical, "channel", channel == null ? "" : channel.name());
        append(canonical, "market", normalizeMarketScope(marketScope));
        append(canonical, "country", normalizeCountryCode(countryCode));
        append(canonical, "city", cityKey == null ? "" : cityKey.trim().toUpperCase(Locale.ROOT));
        append(canonical, "benefitType", benefitType == null ? "" : benefitType.name());
        append(canonical, "benefitValue", normalizeBenefitValue(benefitValue));
        append(canonical, "promo", promo == null ? "" : promo);
        if (promo == null || benefitType == null) {
            append(canonical, "title", title == null ? "" : title);
        }
        return sha256Hex(canonical.toString());
    }

    public static String normalizeMarketScope(String marketScope) {
        if (marketScope == null || marketScope.isBlank()) {
            return DEFAULT_MARKET_SCOPE;
        }
        String normalized = marketScope.trim().toUpperCase(Locale.ROOT);
        return MARKET_SCOPES.contains(normalized) ? normalized : DEFAULT_MARKET_SCOPE;
    }

    public static String normalizeCountryCode(String countryCode) {
        if (countryCode == null || countryCode.isBlank()) {
            return null;
        }
        String normalized = countryCode.trim().toUpperCase(Locale.ROOT);
        return normalized.length() == 2 &&
            Character.isLetter(normalized.charAt(0)) &&
            Character.isLetter(normalized.charAt(1))
            ? normalized
            : null;
    }

    private static String normalizePromoCode(String promoCode) {
        if (promoCode == null || promoCode.isBlank()) {
            return null;
        }
        return promoCode.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeBenefitValue(BigDecimal benefitValue) {
        if (benefitValue == null) {
            return "";
        }
        return benefitValue.stripTrailingZeros().toPlainString();
    }

    private static String normalizeTitle(String titleEn) {
        if (titleEn == null || titleEn.isBlank()) {
            return null;
        }
        String normalized = NON_ALNUM.matcher(titleEn.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
        return normalized.isEmpty() ? null : normalized;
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
