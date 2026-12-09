package com.yutopia.batch.collect;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.stereotype.Component;

import com.yutopia.batch.config.BriefingProperties;

/** Jsoup XML 파서로 RSS 2.0 의 item 을 읽는다. CDATA·엔티티가 섞인 피드도 같은 방식으로 처리한다. */
@Component
public class RssFeedParser {
    private final ZoneId zone;

    public RssFeedParser(BriefingProperties properties) {
        this.zone = properties.zone();
    }

    public List<RawFeedItem> parse(String xml) {
        Document doc = Jsoup.parse(xml, "", Parser.xmlParser());
        List<RawFeedItem> items = new ArrayList<>();
        for (Element item : doc.select("item")) {
            items.add(new RawFeedItem(
                    childText(item, "title"),
                    childText(item, "link"),
                    childText(item, "description"),
                    childText(item, "source"),
                    parseDate(childText(item, "pubDate"))));
        }
        return items;
    }

    private static String childText(Element item, String tag) {
        for (Element child : item.children()) {
            if (child.tagName().equalsIgnoreCase(tag)) {
                String text = child.text();
                return text.isBlank() ? null : text.trim();
            }
        }
        return null;
    }

    /** RFC 1123("Wed, 9 Dec 2026 11:49:54 +0900", "... GMT")와 ISO-8601 을 지원하고 설정 시간대로 변환한다. */
    LocalDateTime parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        try {
            return ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME)
                    .withZoneSameInstant(zone).toLocalDateTime();
        } catch (DateTimeParseException ignored) {
            // fall through
        }
        try {
            return OffsetDateTime.parse(trimmed).atZoneSameInstant(zone).toLocalDateTime();
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }
}
