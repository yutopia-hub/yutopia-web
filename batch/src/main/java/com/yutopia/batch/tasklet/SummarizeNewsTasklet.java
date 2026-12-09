package com.yutopia.batch.tasklet;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

import com.yutopia.batch.ai.NewsSummaryService;
import com.yutopia.batch.config.BatchContextKeys;
import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.dao.FestivalDao;
import com.yutopia.batch.dao.TravelNewsDao;
import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.domain.SummaryStatus;
import com.yutopia.batch.domain.TravelNews;

/**
 * Step 3 — 생성형 AI 요약·번역 (F903).
 * 미처리 기사를 요약해 DB 를 갱신하고(기사마다 즉시 저장 → 중간에 실패해도 진행분 보존),
 * 리포트 대상 기사로 '오늘의 브리핑' 헤드라인을 만들어 다음 Step 으로 전달한다.
 */
@Component
public class SummarizeNewsTasklet implements Tasklet {
    private static final Logger log = LoggerFactory.getLogger(SummarizeNewsTasklet.class);
    /** 한 번에 다루는 요약 대상 상한(안전장치). 수집 상한(소스당 8건)보다 충분히 크다. */
    static final int MAX_TARGETS_PER_RUN = 500;

    private final BriefingProperties properties;
    private final NewsSummaryService summaryService;
    private final TravelNewsDao newsDao;
    private final FestivalDao festivalDao;

    public SummarizeNewsTasklet(BriefingProperties properties, NewsSummaryService summaryService,
            TravelNewsDao newsDao, FestivalDao festivalDao) {
        this.properties = properties;
        this.summaryService = summaryService;
        this.newsDao = newsDao;
        this.festivalDao = festivalDao;
    }

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        LocalDateTime now = LocalDateTime.now(properties.zone());
        int lookback = properties.collect().lookbackHours();
        LocalDateTime cutoff = now.minusHours(lookback);
        BriefingProperties.Ai ai = properties.ai();

        // 저장된 기사는 모두 요약한다(리포트 누락 방지). AI 호출 수는 Run 안에서 max-items-per-run 으로 제한하고,
        // 정보가 많은 입력(본문 > RSS 요약문 > 제목만)부터 AI 에 배정되도록 조회 순서를 정한다.
        List<TravelNews> targets = newsDao.findSummaryTargets(cutoff, summaryService.aiEnabled(), ai.maxRuns(),
                MAX_TARGETS_PER_RUN);
        NewsSummaryService.Run run = summaryService.newRun();
        int done = 0;
        int fallback = 0;
        for (TravelNews news : targets) {
            contribution.incrementReadCount();
            SummaryStatus status = run.summarize(news, now);
            newsDao.updateSummary(news);
            if (status == SummaryStatus.DONE) {
                done++;
            } else {
                fallback++;
            }
        }
        contribution.incrementWriteCount(targets.size());

        List<TravelNews> reportNews = newsDao.findForReport(cutoff, properties.report().newsLimit());
        LocalDate today = now.toLocalDate();
        List<Festival> festivals = festivalDao.findOverlapping(today, today.plusDays(properties.festival().daysAhead()),
                properties.festival().reportLimit());
        String headline = run.headline(reportNews, festivals, lookback);

        log.info("[요약] 모드={} 대상 {}건 → AI {}건, 규칙 기반 {}건{}", summaryService.mode(), targets.size(), done,
                fallback, run.circuitOpen() ? " (서킷 차단 발생)" : "");

        ExecutionContext ctx = chunkContext.getStepContext().getStepExecution().getExecutionContext();
        ctx.putString(BatchContextKeys.AI_MODE, summaryService.mode());
        ctx.putInt(BatchContextKeys.AI_DONE, done);
        ctx.putInt(BatchContextKeys.AI_FALLBACK, fallback);
        ctx.putString(BatchContextKeys.BRIEFING_HEADLINE, headline);
        return RepeatStatus.FINISHED;
    }
}
