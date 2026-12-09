package com.yutopia.batch.config;

import java.time.ZoneId;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** application.yml 의 briefing.* 설정. 수집 소스·주기·AI·리포트 정책을 코드 수정 없이 바꿀 수 있다. */
@ConfigurationProperties("briefing")
public record BriefingProperties(
        @DefaultValue("Asia/Seoul") ZoneId zone,
        @DefaultValue("NONE") StartupRun startupRun,
        @DefaultValue List<Source> sources,
        @DefaultValue Collect collect,
        @DefaultValue Ai ai,
        @DefaultValue Festival festival,
        @DefaultValue Report report) {

    /** 애플리케이션 시작 시 즉시 실행 여부. RUN_AND_EXIT 는 1회 실행 후 종료(수동 실행·CI 용). */
    public enum StartupRun { NONE, RUN, RUN_AND_EXIT }

    /**
     * RSS 수집 소스.
     * @param requireKeyword true 면 여행 키워드가 없는 기사를 버린다(문화 섹션 등 범용 피드용).
     * @param bodySelector 값이 있으면 기사 페이지를 Jsoup 으로 열어 본문을 보강한다.
     */
    public record Source(
            String code,
            String name,
            String url,
            @DefaultValue("ko") String language,
            @DefaultValue("false") boolean requireKeyword,
            String bodySelector,
            @DefaultValue("true") boolean enabled) {
        public boolean fetchesBody() {
            return bodySelector != null && !bodySelector.isBlank();
        }
    }

    public record Collect(
            @DefaultValue("48") int lookbackHours,
            @DefaultValue("20") int maxItemsPerSource,
            @DefaultValue("10") int bodyFetchLimit,
            @DefaultValue("300") long politeDelayMs,
            @DefaultValue("10000") int timeoutMs,
            @DefaultValue("Mozilla/5.0 (compatible; TravelBriefingBatch/1.0)") String userAgent,
            @DefaultValue List<String> keywords,
            @DefaultValue("./output/dataset") String datasetDir) {
    }

    /**
     * @param maxItemsPerRun 1회 실행에서 AI 를 호출할 최대 기사 수(비용 상한)
     * @param maxAttempts 한 실행 안에서 기사 1건당 재시도 포함 최대 호출 수
     * @param maxRuns AI 실패(규칙 기반 대체)한 기사를 다음 실행에서 다시 시도할 최대 횟수
     * @param circuitBreakerThreshold 연속 실패가 이 값에 도달하면 이번 실행에서는 AI 호출을 멈춘다
     */
    public record Ai(
            @DefaultValue("15") int maxItemsPerRun,
            @DefaultValue("2") int maxAttempts,
            @DefaultValue("3") int maxRuns,
            @DefaultValue("1000") long backoffMs,
            @DefaultValue("3") int circuitBreakerThreshold) {
    }

    public record Festival(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("https://apis.data.go.kr/B551011/KorService2") String baseUrl,
            String serviceKey,
            @DefaultValue("14") int daysAhead,
            @DefaultValue("50") int fetchSize,
            @DefaultValue("10") int reportLimit) {
        public boolean hasServiceKey() {
            return serviceKey != null && !serviceKey.isBlank();
        }
    }

    public record Report(
            @DefaultValue("./output/reports") String outputDir,
            @DefaultValue("12") int newsLimit,
            @DefaultValue("true") boolean writeHtml) {
    }
}
