package com.yutopia.batch.ai;

import java.util.List;

import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.domain.NewsSummary;
import com.yutopia.batch.domain.TravelNews;

/** 생성형 AI 호출 경계. 구현체가 없으면(ai 프로필 미사용) 규칙 기반 요약으로 대체된다. */
public interface SummaryClient {

    /** 리포트·DB 에 기록할 모델 이름(예: "OpenAI gpt-4o-mini"). */
    String modelName();

    /** 기사 1건 요약 + 제목 번역 + 분류. 실패하면 RuntimeException 을 던진다. */
    NewsSummary summarize(TravelNews news);

    /** 요약된 기사·축제 목록으로 '오늘의 여행 브리핑' 문단을 만든다. */
    String writeHeadline(List<TravelNews> news, List<Festival> festivals);
}
