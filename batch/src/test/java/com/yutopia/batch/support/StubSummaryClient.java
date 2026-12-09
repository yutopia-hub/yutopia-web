package com.yutopia.batch.support;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.yutopia.batch.ai.SummaryClient;
import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.domain.NewsSummary;
import com.yutopia.batch.domain.TravelNews;

/** 생성형 AI 대역. 제목에 "실패"가 있으면 예외를 던져 대체(FALLBACK) 경로를 검증한다. */
public class StubSummaryClient implements SummaryClient {
    public static final String HEADLINE = "테스트 헤드라인: 겨울 축제와 여행 소식이 많았습니다.";

    public final AtomicInteger calls = new AtomicInteger();
    public volatile boolean failAll;

    @Override
    public String modelName() {
        return "Stub AI";
    }

    @Override
    public NewsSummary summarize(TravelNews news) {
        calls.incrementAndGet();
        if (failAll || news.getTitle().contains("실패")) {
            throw new IllegalStateException("stub AI 오류");
        }
        String titleKo = news.isForeign() ? "[번역] " + news.getTitle() : news.getTitle();
        String titleEn = news.isForeign() ? news.getTitle() : "[EN] " + news.getTitle();
        return new NewsSummary(titleKo, titleEn, "요약: " + news.getTitle(),
                news.getTitle().contains("축제") ? "축제·행사" : "엉뚱한 분류", List.of("겨울", "여행"));
    }

    @Override
    public String writeHeadline(List<TravelNews> news, List<Festival> festivals) {
        calls.incrementAndGet();
        if (failAll) {
            throw new IllegalStateException("stub AI 오류");
        }
        return HEADLINE;
    }

    public void reset() {
        calls.set(0);
        failAll = false;
    }
}
