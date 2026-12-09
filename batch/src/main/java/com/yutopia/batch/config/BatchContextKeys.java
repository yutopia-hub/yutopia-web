package com.yutopia.batch.config;

/**
 * Step 간 데이터 전달에 쓰는 ExecutionContext 키.
 * 각 Tasklet 은 자기 StepExecution 의 ExecutionContext 에 값을 쓰고,
 * ExecutionContextPromotionListener 가 Step 종료 시 Job ExecutionContext 로 승격한다.
 * 다음 Step 과 JobExecutionListener 는 Job ExecutionContext 에서 값을 읽는다.
 */
public final class BatchContextKeys {
    private BatchContextKeys() {
    }

    // collectNewsStep
    public static final String NEWS_FETCHED = "news.fetched";
    public static final String NEWS_SAVED = "news.saved";
    public static final String NEWS_DUPLICATED = "news.duplicated";
    public static final String NEWS_FILTERED = "news.filtered";
    public static final String NEWS_SOURCE_ERRORS = "news.sourceErrors";
    public static final String NEWS_DATASET_PATH = "news.datasetPath";

    // collectFestivalStep
    public static final String FESTIVAL_SAVED = "festival.saved";
    public static final String FESTIVAL_STATUS = "festival.status";

    // summarizeNewsStep
    public static final String AI_MODE = "ai.mode";
    public static final String AI_DONE = "ai.done";
    public static final String AI_FALLBACK = "ai.fallback";
    public static final String BRIEFING_HEADLINE = "briefing.headline";

    // generateReportStep
    public static final String REPORT_PDF_PATH = "report.pdfPath";
    public static final String REPORT_NEWS_COUNT = "report.newsCount";

    // BriefingJobListener
    public static final String REPORT_ID = "report.id";

    public static final String[] COLLECT_NEWS_KEYS = {
            NEWS_FETCHED, NEWS_SAVED, NEWS_DUPLICATED, NEWS_FILTERED, NEWS_SOURCE_ERRORS, NEWS_DATASET_PATH };
    public static final String[] COLLECT_FESTIVAL_KEYS = { FESTIVAL_SAVED, FESTIVAL_STATUS };
    public static final String[] SUMMARIZE_KEYS = { AI_MODE, AI_DONE, AI_FALLBACK, BRIEFING_HEADLINE };
    public static final String[] REPORT_KEYS = { REPORT_PDF_PATH, REPORT_NEWS_COUNT };
}
