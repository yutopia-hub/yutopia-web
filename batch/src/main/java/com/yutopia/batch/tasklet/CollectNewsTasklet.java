package com.yutopia.batch.tasklet;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

import com.yutopia.batch.collect.ArticleBodyExtractor;
import com.yutopia.batch.collect.DatasetExporter;
import com.yutopia.batch.collect.HttpFetcher;
import com.yutopia.batch.collect.NewsCleaner;
import com.yutopia.batch.collect.RawFeedItem;
import com.yutopia.batch.collect.RssFeedParser;
import com.yutopia.batch.config.BatchContextKeys;
import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.dao.TravelNewsDao;
import com.yutopia.batch.domain.ContentLevel;
import com.yutopia.batch.domain.TravelNews;

/**
 * Step 1 — 여행 뉴스 수집·가공·저장 (F901, F902).
 * 소스별로 RSS 조회 → 정제 → 중복 제거 → (가능하면) 본문 보강 → DB 저장 → 데이터셋 CSV 기록.
 * 한 소스가 실패해도 나머지 소스는 계속 수집하고, 모든 소스가 실패하면 Step 을 실패시킨다.
 */
@Component
public class CollectNewsTasklet implements Tasklet {
    private static final Logger log = LoggerFactory.getLogger(CollectNewsTasklet.class);

    private final BriefingProperties properties;
    private final HttpFetcher fetcher;
    private final RssFeedParser parser;
    private final NewsCleaner cleaner;
    private final ArticleBodyExtractor bodyExtractor;
    private final DatasetExporter exporter;
    private final TravelNewsDao newsDao;

    public CollectNewsTasklet(BriefingProperties properties, HttpFetcher fetcher, RssFeedParser parser,
            NewsCleaner cleaner, ArticleBodyExtractor bodyExtractor, DatasetExporter exporter, TravelNewsDao newsDao) {
        this.properties = properties;
        this.fetcher = fetcher;
        this.parser = parser;
        this.cleaner = cleaner;
        this.bodyExtractor = bodyExtractor;
        this.exporter = exporter;
        this.newsDao = newsDao;
    }

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) throws Exception {
        BriefingProperties.Collect settings = properties.collect();
        LocalDateTime now = LocalDateTime.now(properties.zone());
        LocalDateTime cutoff = now.minusHours(settings.lookbackHours());

        List<BriefingProperties.Source> sources = properties.sources().stream()
                .filter(BriefingProperties.Source::enabled).toList();
        if (sources.isEmpty()) {
            throw new IllegalStateException("활성화된 수집 소스(briefing.sources)가 없습니다.");
        }

        int fetched = 0;
        int saved = 0;
        int duplicated = 0;
        int filtered = 0;
        int bodyFetches = 0;
        int failedSources = 0;
        List<String> errors = new ArrayList<>();
        List<TravelNews> savedNews = new ArrayList<>();
        Set<String> seenTitles = new HashSet<>();

        for (BriefingProperties.Source source : sources) {
            if (source != sources.get(0)) {
                pause(settings.politeDelayMs()); // 같은 호스트 연속 요청으로 인한 429 완화
            }
            List<RawFeedItem> items;
            try {
                items = parser.parse(fetcher.fetch(source.url()));
            } catch (Exception e) {
                failedSources++;
                errors.add(source.code() + ": " + e.getMessage());
                log.warn("[수집] {} 실패: {}", source.code(), e.toString());
                continue;
            }
            fetched += items.size();
            NewsCleaner.CleanResult cleaned = cleaner.clean(source, items, cutoff, now);
            filtered += cleaned.filtered();

            int kept = 0;
            for (TravelNews news : cleaned.news()) {
                if (kept >= settings.maxItemsPerSource()) {
                    break;
                }
                contribution.incrementReadCount();
                // 같은 사건을 여러 언론사가 쓴 경우(정규화 제목 동일) + 이미 저장된 링크는 건너뛴다.
                if (!seenTitles.add(news.getTitleHash()) || newsDao.countByLinkHash(news.getLinkHash()) > 0) {
                    duplicated++;
                    continue;
                }
                kept++;
                if (source.fetchesBody() && bodyFetches < settings.bodyFetchLimit()) {
                    bodyFetches++;
                    enrichBody(news, source);
                    pause(settings.politeDelayMs());
                }
                if (newsDao.insertIgnore(news) == 1) {
                    saved++;
                    savedNews.add(news);
                } else {
                    duplicated++;
                }
            }
            log.info("[수집] {}: 원본 {}건 → 정제 {}건(제외 {}), 이번 소스 신규 {}건", source.code(), items.size(),
                    cleaned.news().size(), cleaned.filtered(), kept);
        }

        if (failedSources == sources.size()) {
            throw new IllegalStateException("모든 수집 소스가 실패했습니다: " + String.join(" | ", errors));
        }
        contribution.incrementWriteCount(saved);

        Path dataset = exporter.exportNews(savedNews, now);
        log.info("[수집] 완료 - 조회 {}건, 신규 저장 {}건, 중복 {}건, 제외 {}건, 본문 보강 {}건, 데이터셋 {}", fetched, saved,
                duplicated, filtered, bodyFetches, dataset);

        ExecutionContext ctx = chunkContext.getStepContext().getStepExecution().getExecutionContext();
        ctx.putInt(BatchContextKeys.NEWS_FETCHED, fetched);
        ctx.putInt(BatchContextKeys.NEWS_SAVED, saved);
        ctx.putInt(BatchContextKeys.NEWS_DUPLICATED, duplicated);
        ctx.putInt(BatchContextKeys.NEWS_FILTERED, filtered);
        ctx.putString(BatchContextKeys.NEWS_SOURCE_ERRORS, String.join(" | ", errors));
        ctx.putString(BatchContextKeys.NEWS_DATASET_PATH, dataset.toString());
        return RepeatStatus.FINISHED;
    }

    private void enrichBody(TravelNews news, BriefingProperties.Source source) {
        try {
            bodyExtractor.extract(news.getLink(), source.bodySelector()).ifPresent(body -> {
                news.setContent(body);
                news.setContentLevel(ContentLevel.BODY);
            });
        } catch (Exception e) {
            // 본문 보강은 선택 사항: 실패해도 RSS 설명으로 계속 진행한다.
            log.debug("[수집] 본문 보강 실패 {}: {}", news.getLink(), e.toString());
        }
    }

    private static void pause(long ms) {
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
