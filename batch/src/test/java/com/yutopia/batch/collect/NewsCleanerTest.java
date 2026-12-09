package com.yutopia.batch.collect;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.yutopia.batch.domain.ContentLevel;
import com.yutopia.batch.domain.TravelNews;
import com.yutopia.batch.support.TestProperties;

class NewsCleanerTest {
    private final NewsCleaner cleaner = new NewsCleaner(TestProperties.create());
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 9, 9, 0);
    private final LocalDateTime cutoff = now.minusHours(48);

    @Test
    void 구글뉴스_제목꼬리와_제목반복_설명을_제거한다() {
        RawFeedItem item = new RawFeedItem("강릉 여행 인기 - 여행신문", "https://a.example/1",
                "<a href=\"https://a.example/1\">강릉 여행 인기</a>&nbsp;&nbsp;<font>여행신문</font>", "여행신문",
                now.minusHours(1));

        TravelNews news = cleaner.clean(TestProperties.source(false), List.of(item), cutoff, now).news().get(0);

        assertThat(news.getTitle()).isEqualTo("강릉 여행 인기");
        assertThat(news.getPublisher()).isEqualTo("여행신문");
        assertThat(news.getDescription()).isNull();
        assertThat(news.getContentLevel()).isEqualTo(ContentLevel.TITLE_ONLY);
        assertThat(news.getLinkHash()).hasSize(64);
    }

    @Test
    void 기사_머리말과_기자_서명_엔티티를_정리한다() {
        assertThat(cleaner.cleanBody("(서울=연합뉴스) 홍길동 기자 = 겨울 &apos;축제&apos;가   열린다. 홍길동 기자 hong@yna.co.kr"))
                .isEqualTo("겨울 '축제'가 열린다.");
        assertThat(cleaner.cleanBody("<p> </p>")).isNull();
    }

    @Test
    void 기간밖_무효_키워드없는_기사를_걸러낸다() {
        List<RawFeedItem> items = List.of(
                new RawFeedItem("오래된 여행 소식", "https://a.example/old", null, null, now.minusDays(5)),
                new RawFeedItem("링크 없음 여행", null, null, null, now),
                new RawFeedItem("신간 소설 출간", "https://a.example/book", "작가가 책을 냈다", null, now),
                new RawFeedItem("제주 관광객 증가", "https://a.example/jeju", "관광객이 늘었다", null, null));

        NewsCleaner.CleanResult result = cleaner.clean(TestProperties.source(true), items, cutoff, now);

        assertThat(result.news()).extracting(TravelNews::getTitle).containsExactly("제주 관광객 증가");
        assertThat(result.filteredOld()).isEqualTo(1);
        assertThat(result.filteredInvalid()).isEqualTo(1);
        assertThat(result.filteredIrrelevant()).isEqualTo(1);
        assertThat(result.news().get(0).getKeywordHits()).isEqualTo("관광");
        assertThat(result.news().get(0).getContentLevel()).isEqualTo(ContentLevel.SNIPPET);
    }

    @Test
    void 같은_사건_다른_언론사_제목은_같은_해시가_된다() {
        assertThat(NewsCleaner.titleKey("강릉, 겨울 바다 '인기'")).isEqualTo(NewsCleaner.titleKey("강릉 겨울 바다 인기"));
    }

    @Test
    void URL_형태의_언론사는_도메인만_남긴다() {
        assertThat(NewsCleaner.publisherName("http://www.reporter.example.com/")).isEqualTo("reporter.example.com");
        assertThat(NewsCleaner.publisherName("연합뉴스")).isEqualTo("연합뉴스");
    }

    @Test
    void 언론사가_URL이어도_제목_꼬리를_제거한다() {
        RawFeedItem item = new RawFeedItem("화천 얼음 축제 공개 - http://www.reporter.example.com/",
                "https://a.example/2", "<a>화천 얼음 축제 공개</a> <font>http://www.reporter.example.com/</font>",
                "http://www.reporter.example.com/", now);

        TravelNews news = cleaner.clean(TestProperties.source(false), List.of(item), cutoff, now).news().get(0);

        assertThat(news.getTitle()).isEqualTo("화천 얼음 축제 공개");
        assertThat(news.getPublisher()).isEqualTo("reporter.example.com");
        assertThat(news.getContentLevel()).isEqualTo(ContentLevel.TITLE_ONLY);
    }

    @Test
    void 긴_문자열은_말줄임표로_자른다() {
        assertThat(NewsCleaner.clip("가나다라마바사", 4)).isEqualTo("가나다…");
        assertThat(NewsCleaner.clip("짧음", 4)).isEqualTo("짧음");
    }
}
