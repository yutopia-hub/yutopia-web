package com.yutopia.batch.collect;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.yutopia.batch.support.TestProperties;

class RssFeedParserTest {
    private final RssFeedParser parser = new RssFeedParser(TestProperties.create());

    @Test
    void CDATA와_엔티티가_섞인_RSS를_읽는다() {
        String xml = """
                <rss><channel>
                <item><title><![CDATA[축제 & 여행]]></title><link>https://a.example/1</link>
                  <pubDate>Wed, 9 Dec 2026 11:49:54 +0900</pubDate>
                  <description>&lt;b&gt;굵게&lt;/b&gt;</description><source url="x">언론사</source></item>
                <item><title>날짜 없음</title><link>https://a.example/2</link></item>
                </channel></rss>""";

        List<RawFeedItem> items = parser.parse(xml);

        assertThat(items).hasSize(2);
        assertThat(items.get(0).title()).isEqualTo("축제 & 여행");
        assertThat(items.get(0).description()).isEqualTo("<b>굵게</b>");
        assertThat(items.get(0).publisher()).isEqualTo("언론사");
        assertThat(items.get(0).publishedAt()).isEqualTo(LocalDateTime.of(2026, 12, 9, 11, 49, 54));
        assertThat(items.get(1).publishedAt()).isNull();
    }

    @Test
    void GMT와_ISO_날짜를_서울시간으로_바꾼다() {
        assertThat(parser.parseDate("Wed, 09 Dec 2026 01:40:39 GMT")).isEqualTo(LocalDateTime.of(2026, 12, 9, 10, 40, 39));
        assertThat(parser.parseDate("2026-12-09T00:00:00Z")).isEqualTo(LocalDateTime.of(2026, 12, 9, 9, 0));
        assertThat(parser.parseDate("어제")).isNull();
    }
}
