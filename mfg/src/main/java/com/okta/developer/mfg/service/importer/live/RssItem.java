package com.okta.developer.mfg.service.importer.live;

import java.util.List;

/**
 * One {@code <item>} from a WordPress RSS 2.0 feed. The {@code index} is the item's zero-based position in
 * document order within the feed's {@code <channel>}. Text fields are trimmed {@code textContent} values, so
 * CDATA payloads (including embedded HTML) are preserved verbatim; missing or blank fields are {@code null}.
 */
public record RssItem(int index, String title, String link, String guid, String pubDate, List<String> categories, String description) {
    public RssItem {
        categories = categories == null ? List.of() : List.copyOf(categories);
    }
}
