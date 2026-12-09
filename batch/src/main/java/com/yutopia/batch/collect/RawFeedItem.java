package com.yutopia.batch.collect;

import java.time.LocalDateTime;

/** RSS item 을 정제하기 전 원본 형태. */
public record RawFeedItem(String title, String link, String description, String publisher, LocalDateTime publishedAt) {
}
