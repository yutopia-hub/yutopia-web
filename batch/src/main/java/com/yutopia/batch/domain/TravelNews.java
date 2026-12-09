package com.yutopia.batch.domain;

import java.time.LocalDateTime;

import lombok.Data;

/** briefing_news 테이블과 매핑되는 여행 뉴스 엔티티. 수집(원문 정제) → AI 요약 결과까지 한 행에 관리한다. */
@Data
public class TravelNews {
    private Long newsId;
    private String sourceCode;
    private String sourceName;
    private String publisher;
    private String language;
    private String title;
    private String link;
    private String linkHash;
    private String titleHash;
    private String description;
    private String content;
    private ContentLevel contentLevel;
    private LocalDateTime publishedAt;
    private LocalDateTime collectedAt;
    private String keywordHits;

    private SummaryStatus summaryStatus = SummaryStatus.PENDING;
    private String titleKo;
    private String titleEn;
    private String summaryKo;
    private String category;
    private String keywords;
    private int aiAttempts;
    private String aiError;
    private LocalDateTime summarizedAt;

    /** AI 입력에 사용할 가장 풍부한 텍스트(본문 > RSS 설명 > 없음). */
    public String bestText() {
        if (content != null && !content.isBlank()) {
            return content;
        }
        return description;
    }

    /** 리포트 표시용 제목(한국어 번역 제목 우선). */
    public String displayTitle() {
        return titleKo != null && !titleKo.isBlank() ? titleKo : title;
    }

    public boolean isForeign() {
        return language != null && !language.startsWith("ko");
    }
}
