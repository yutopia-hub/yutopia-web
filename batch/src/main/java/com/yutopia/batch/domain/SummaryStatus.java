package com.yutopia.batch.domain;

public enum SummaryStatus {
    /** 수집만 되고 아직 요약 전 */
    PENDING,
    /** 생성형 AI 요약/번역 완료 */
    DONE,
    /** AI 비활성화 또는 호출 실패로 규칙 기반 요약을 대신 저장(다음 실행에서 AI 재시도 가능) */
    FALLBACK
}
