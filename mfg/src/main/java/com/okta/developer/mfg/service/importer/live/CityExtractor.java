package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.importer.CityRegistry.City;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Matches city names from the curated {@link CityRegistry} against free-form Arabic or English text. Aliases are
 * built from each registry city's {@code nameEn} and {@code nameAr} plus short Arabic forms that map only to
 * registry cities; Latin aliases require word boundaries while Arabic aliases are matched as substrings of
 * normalized text (diacritics/tatweel stripped, alef/ta-marbuta/ya variants unified). The returned set is distinct
 * and ordered by registry order.
 */
public final class CityExtractor {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private static final Map<String, List<String>> CURATED_ARABIC_ALIASES = Map.ofEntries(
        Map.entry("RIYADH", List.of("الرياض")),
        Map.entry("JEDDAH", List.of("جدة", "جده")),
        Map.entry("MECCA", List.of("مكة", "مكه", "مكة المكرمة", "مكه المكرمه")),
        Map.entry("MEDINA", List.of("المدينة", "المدينه", "المدينة المنورة", "المدينه المنوره")),
        Map.entry("TAIF", List.of("الطائف", "الطايف")),
        Map.entry("DAMMAM", List.of("الدمام")),
        Map.entry("KHOBAR", List.of("الخبر")),
        Map.entry("DHAHRAN", List.of("الظهران")),
        Map.entry("AL_AHSA", List.of("الأحساء", "الاحساء")),
        Map.entry("JUBAIL", List.of("الجبيل")),
        Map.entry("QATIF", List.of("القطيف")),
        Map.entry("YANBU", List.of("ينبع")),
        Map.entry("ALULA", List.of("العلا")),
        Map.entry("TABUK", List.of("تبوك")),
        Map.entry("BURAYDAH", List.of("بريدة", "بريده")),
        Map.entry("HAIL", List.of("حائل", "حايل")),
        Map.entry("ABHA", List.of("أبها", "ابها")),
        Map.entry("KHAMIS_MUSHAIT", List.of("خميس مشيط")),
        Map.entry("JAZAN", List.of("جازان", "جيزان")),
        Map.entry("NAJRAN", List.of("نجران")),
        Map.entry("AL_BAHAH", List.of("الباحة", "الباحه")),
        Map.entry("SAKAKA", List.of("سكاكا")),
        Map.entry("ARAR", List.of("عرعر"))
    );

    private final List<CityAliases> cities;

    public CityExtractor(CityRegistry registry) {
        if (registry == null) {
            throw new IllegalArgumentException("CityRegistry is required");
        }
        List<CityAliases> built = new ArrayList<>();
        for (City city : registry.cities()) {
            LinkedHashSet<String> aliases = new LinkedHashSet<>();
            addAlias(aliases, city.nameEn());
            addAlias(aliases, city.nameAr());
            for (String alias : CURATED_ARABIC_ALIASES.getOrDefault(city.key(), List.of())) {
                addAlias(aliases, alias);
            }
            built.add(new CityAliases(city.nameEn(), List.copyOf(aliases)));
        }
        this.cities = List.copyOf(built);
    }

    public Set<String> findCities(String... texts) {
        if (texts == null || texts.length == 0) {
            return Set.of();
        }
        List<String> normalizedTexts = new ArrayList<>();
        for (String text : texts) {
            if (text != null && !text.isBlank()) {
                normalizedTexts.add(normalize(text));
            }
        }
        if (normalizedTexts.isEmpty()) {
            return Set.of();
        }
        LinkedHashSet<String> found = new LinkedHashSet<>();
        for (CityAliases city : cities) {
            for (String alias : city.aliases()) {
                if (matchesAny(normalizedTexts, alias)) {
                    found.add(city.nameEn());
                    break;
                }
            }
        }
        return Collections.unmodifiableSet(found);
    }

    private static void addAlias(Set<String> aliases, String raw) {
        if (raw == null || raw.isBlank()) {
            return;
        }
        String normalized = normalize(raw);
        if (!normalized.isEmpty()) {
            aliases.add(normalized);
        }
    }

    private static boolean matchesAny(List<String> normalizedTexts, String alias) {
        boolean latin = isAscii(alias);
        for (String text : normalizedTexts) {
            if (latin ? containsLatinWord(text, alias) : text.contains(alias)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsLatinWord(String text, String alias) {
        int from = 0;
        while (true) {
            int index = text.indexOf(alias, from);
            if (index < 0) {
                return false;
            }
            int end = index + alias.length();
            boolean startOk = index == 0 || !isAsciiAlnum(text.charAt(index - 1));
            boolean endOk = end >= text.length() || !isAsciiAlnum(text.charAt(end));
            if (startOk && endOk) {
                return true;
            }
            from = index + 1;
        }
    }

    private static String normalize(String text) {
        String lower = text.toLowerCase(Locale.ROOT).replace('\u00A0', ' ');
        StringBuilder out = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if ((c >= '\u064B' && c <= '\u065F') || c == '\u0670' || c == '\u0640' || (c >= '\u06D6' && c <= '\u06ED')) {
                continue;
            }
            switch (c) {
                case '\u0622', '\u0623', '\u0625', '\u0671' -> c = '\u0627';
                case '\u0629' -> c = '\u0647';
                case '\u0649' -> c = '\u064A';
                default -> {
                }
            }
            out.append(c);
        }
        return WHITESPACE.matcher(out).replaceAll(" ").trim();
    }

    private static boolean isAscii(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) > 0x7F) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAsciiAlnum(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    private record CityAliases(String nameEn, List<String> aliases) {}
}
