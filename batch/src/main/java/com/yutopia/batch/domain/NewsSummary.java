package com.yutopia.batch.domain;

import java.util.List;

/**
 * 생성형 AI 의 구조화 응답(JSON → record).
 *
 * @param titleKo  한국어 제목(영문 기사는 번역)
 * @param titleEn  영어 제목(국문 기사는 번역)
 * @param summaryKo 한국어 2~3문장 요약
 * @param category {@link NewsCategory} 라벨 중 하나
 * @param keywords 핵심 키워드 1~3개
 */
public record NewsSummary(String titleKo, String titleEn, String summaryKo, String category, List<String> keywords) {
}
