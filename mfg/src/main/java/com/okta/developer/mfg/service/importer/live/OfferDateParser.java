package com.okta.developer.mfg.service.importer.live;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts validity end dates from free-form Arabic/English offer titles and descriptions. Dates are accepted only
 * shortly after an expiry keyword (Arabic or English) so publication dates and other unrelated dates are ignored.
 * Supported date shapes are ISO {@code yyyy-MM-dd}, numeric {@code d-M-yyyy}/{@code d/M/yyyy}, Arabic month names
 * ({@code يناير}..{@code ديسمبر}) and English month names (full or abbreviated). When a range follows a keyword the
 * last valid date wins; ordinary text without an expiry keyword or with impossible dates yields empty.
 */
public final class OfferDateParser {

    private static final int KEYWORD_WINDOW = 50;
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private static final Map<String, Integer> ARABIC_MONTHS = months(
        List.of(
            Map.entry("يناير", 1),
            Map.entry("فبراير", 2),
            Map.entry("مارس", 3),
            Map.entry("ابريل", 4),
            Map.entry("مايو", 5),
            Map.entry("يونيو", 6),
            Map.entry("يوليو", 7),
            Map.entry("اغسطس", 8),
            Map.entry("سبتمبر", 9),
            Map.entry("اكتوبر", 10),
            Map.entry("نوفمبر", 11),
            Map.entry("ديسمبر", 12)
        )
    );

    private static final Map<String, Integer> ENGLISH_MONTHS = months(
        List.of(
            Map.entry("january", 1),
            Map.entry("february", 2),
            Map.entry("march", 3),
            Map.entry("april", 4),
            Map.entry("may", 5),
            Map.entry("june", 6),
            Map.entry("july", 7),
            Map.entry("august", 8),
            Map.entry("september", 9),
            Map.entry("october", 10),
            Map.entry("november", 11),
            Map.entry("december", 12),
            Map.entry("sept", 9),
            Map.entry("sep", 9),
            Map.entry("jan", 1),
            Map.entry("feb", 2),
            Map.entry("mar", 3),
            Map.entry("apr", 4),
            Map.entry("jun", 6),
            Map.entry("jul", 7),
            Map.entry("aug", 8),
            Map.entry("oct", 10),
            Map.entry("nov", 11),
            Map.entry("dec", 12)
        )
    );

    private static final List<String> EXPIRY_KEYWORDS = List.of(
        "تنتهي",
        "ينتهي",
        "تنتهى",
        "حتى",
        "لغاية",
        "ends",
        "valid until",
        "valid to",
        "expires",
        "expire"
    )
        .stream()
        .map(OfferDateParser::normalize)
        .distinct()
        .toList();

    private static final Pattern DATE_PATTERN = Pattern.compile(
        "(?<!\\d)(?<iso>(?<isoYear>\\d{4})-(?<isoMonth>\\d{1,2})-(?<isoDay>\\d{1,2}))(?!\\d)" +
            "|(?<!\\d)(?<numeric>(?<numDay>\\d{1,2})(?<numSep>[-/])(?<numMonth>\\d{1,2})\\k<numSep>(?<numYear>\\d{4}))(?!\\d)" +
            "|(?<!\\d)(?<arabic>(?<arDay>\\d{1,2})\\s+(?<arMonth>" +
            patternMonths(ARABIC_MONTHS) +
            ")\\s+(?<arYear>\\d{4}))(?!\\d)" +
            "|(?<!\\d)(?<englishDmy>(?<enDay>\\d{1,2})\\s+(?<enMonth>" +
            patternMonths(ENGLISH_MONTHS) +
            ")\\s+(?<enYear>\\d{4}))(?!\\d)" +
            "|(?<![\\p{L}\\d])(?<englishMdy>(?<enMdyMonth>" +
            patternMonths(ENGLISH_MONTHS) +
            ")\\s+(?<enMdyDay>\\d{1,2}),?\\s+(?<enMdyYear>\\d{4}))(?!\\d)"
    );

    private OfferDateParser() {}

    public static Optional<LocalDate> parseEndDate(String... texts) {
        if (texts == null) {
            return Optional.empty();
        }
        for (String text : texts) {
            Optional<LocalDate> parsed = parseFirstEndDate(text);
            if (parsed.isPresent()) {
                return parsed;
            }
        }
        return Optional.empty();
    }

    public static List<LocalDate> extractDates(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return extractDatesNormalized(normalize(text));
    }

    private static Optional<LocalDate> parseFirstEndDate(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        String normalized = normalize(text);
        for (KeywordHit hit : keywordHits(normalized)) {
            int from = hit.end();
            int to = Math.min(normalized.length(), from + KEYWORD_WINDOW);
            if (from >= to) {
                continue;
            }
            List<LocalDate> dates = extractDatesNormalized(normalized.substring(from, to));
            if (!dates.isEmpty()) {
                return Optional.of(dates.get(dates.size() - 1));
            }
        }
        return Optional.empty();
    }

    private static List<KeywordHit> keywordHits(String text) {
        List<KeywordHit> hits = new ArrayList<>();
        for (String keyword : EXPIRY_KEYWORDS) {
            boolean latin = isAscii(keyword);
            int from = 0;
            while (from < text.length()) {
                int index = text.indexOf(keyword, from);
                if (index < 0) {
                    break;
                }
                int end = index + keyword.length();
                if (!latin || hasLatinBoundaries(text, index, end)) {
                    hits.add(new KeywordHit(index, end));
                }
                from = index + 1;
            }
        }
        hits.sort(
            Comparator.comparingInt(KeywordHit::start).thenComparing(Comparator.<KeywordHit>comparingInt(KeywordHit::end).reversed())
        );
        return hits;
    }

    private static boolean hasLatinBoundaries(String text, int start, int end) {
        boolean startOk = start == 0 || !isAsciiAlnum(text.charAt(start - 1));
        boolean endOk = end >= text.length() || !isAsciiAlnum(text.charAt(end));
        return startOk && endOk;
    }

    private static List<LocalDate> extractDatesNormalized(String text) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        Matcher matcher = DATE_PATTERN.matcher(text);
        List<LocalDate> dates = new ArrayList<>();
        while (matcher.find()) {
            LocalDate date = toDate(matcher);
            if (date != null) {
                dates.add(date);
            }
        }
        return List.copyOf(dates);
    }

    private static LocalDate toDate(Matcher matcher) {
        try {
            if (matcher.group("iso") != null) {
                return LocalDate.of(
                    Integer.parseInt(matcher.group("isoYear")),
                    Integer.parseInt(matcher.group("isoMonth")),
                    Integer.parseInt(matcher.group("isoDay"))
                );
            }
            if (matcher.group("numeric") != null) {
                return LocalDate.of(
                    Integer.parseInt(matcher.group("numYear")),
                    Integer.parseInt(matcher.group("numMonth")),
                    Integer.parseInt(matcher.group("numDay"))
                );
            }
            if (matcher.group("arabic") != null) {
                return monthDate(matcher.group("arYear"), ARABIC_MONTHS, matcher.group("arMonth"), matcher.group("arDay"));
            }
            if (matcher.group("englishDmy") != null) {
                return monthDate(matcher.group("enYear"), ENGLISH_MONTHS, matcher.group("enMonth"), matcher.group("enDay"));
            }
            if (matcher.group("englishMdy") != null) {
                return monthDate(matcher.group("enMdyYear"), ENGLISH_MONTHS, matcher.group("enMdyMonth"), matcher.group("enMdyDay"));
            }
        } catch (DateTimeException | NumberFormatException e) {
            return null;
        }
        return null;
    }

    private static LocalDate monthDate(String year, Map<String, Integer> months, String monthName, String day) {
        Integer month = months.get(monthName);
        if (month == null) {
            return null;
        }
        return LocalDate.of(Integer.parseInt(year), month, Integer.parseInt(day));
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

    private static Map<String, Integer> months(List<Map.Entry<String, Integer>> entries) {
        Map<String, Integer> months = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : entries) {
            months.put(entry.getKey(), entry.getValue());
        }
        return java.util.Collections.unmodifiableMap(months);
    }

    private static String patternMonths(Map<String, Integer> months) {
        return String.join("|", months.keySet());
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

    private record KeywordHit(int start, int end) {}
}
