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

import com.yutopia.batch.collect.DatasetExporter;
import com.yutopia.batch.collect.TourApiFestivalClient;
import com.yutopia.batch.config.BatchContextKeys;
import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.dao.FestivalDao;
import com.yutopia.batch.domain.Festival;

/**
 * Step 2 — 공공 API(TourAPI) 축제 정보 수집·저장 (F901, F902).
 * 보조 데이터이므로 인증키가 없거나 API 가 실패해도 Job 을 멈추지 않고 상태(SKIPPED/FAILED)만 다음 Step 에 전달한다.
 */
@Component
public class CollectFestivalTasklet implements Tasklet {
    private static final Logger log = LoggerFactory.getLogger(CollectFestivalTasklet.class);

    private final BriefingProperties properties;
    private final TourApiFestivalClient client;
    private final FestivalDao festivalDao;
    private final DatasetExporter exporter;

    public CollectFestivalTasklet(BriefingProperties properties, TourApiFestivalClient client, FestivalDao festivalDao,
            DatasetExporter exporter) {
        this.properties = properties;
        this.client = client;
        this.festivalDao = festivalDao;
        this.exporter = exporter;
    }

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) throws Exception {
        ExecutionContext ctx = chunkContext.getStepContext().getStepExecution().getExecutionContext();
        BriefingProperties.Festival settings = properties.festival();
        if (!settings.enabled() || !settings.hasServiceKey()) {
            log.info("[축제] TourAPI 키가 없거나 비활성화되어 건너뜁니다(TOUR_API_SERVICE_KEY).");
            ctx.putInt(BatchContextKeys.FESTIVAL_SAVED, 0);
            ctx.putString(BatchContextKeys.FESTIVAL_STATUS, "SKIPPED");
            return RepeatStatus.FINISHED;
        }

        LocalDateTime now = LocalDateTime.now(properties.zone());
        LocalDate today = now.toLocalDate();
        LocalDate until = today.plusDays(settings.daysAhead());
        try {
            List<Festival> festivals = client.fetchFrom(today, now).stream()
                    .filter(f -> !f.getEndDate().isBefore(today) && !f.getStartDate().isAfter(until))
                    .toList();
            int saved = 0;
            for (Festival festival : festivals) {
                contribution.incrementReadCount();
                festivalDao.upsert(festival);
                saved++;
            }
            contribution.incrementWriteCount(saved);
            exporter.exportFestivals(festivals, now);
            log.info("[축제] {} ~ {} 기간 축제 {}건 저장", today, until, saved);
            ctx.putInt(BatchContextKeys.FESTIVAL_SAVED, saved);
            ctx.putString(BatchContextKeys.FESTIVAL_STATUS, "OK");
        } catch (Exception e) {
            log.warn("[축제] TourAPI 수집 실패 - 기존 저장 데이터로 리포트를 만듭니다: {}", e.toString());
            ctx.putInt(BatchContextKeys.FESTIVAL_SAVED, 0);
            ctx.putString(BatchContextKeys.FESTIVAL_STATUS, "FAILED: " + e.getMessage());
        }
        return RepeatStatus.FINISHED;
    }
}
