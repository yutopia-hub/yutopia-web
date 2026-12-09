package com.yutopia.batch.domain;

/** 수집된 기사 텍스트의 풍부함. AI 요약 품질에 직접 영향을 주므로 리포트·고찰에서 함께 분석한다. */
public enum ContentLevel {
    /** 제목만 있음 (예: Google 뉴스 RSS) */
    TITLE_ONLY("제목만"),
    /** RSS 설명(요약문) 있음 */
    SNIPPET("RSS 요약문"),
    /** 기사 본문까지 수집 */
    BODY("본문");

    private final String label;

    ContentLevel(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
