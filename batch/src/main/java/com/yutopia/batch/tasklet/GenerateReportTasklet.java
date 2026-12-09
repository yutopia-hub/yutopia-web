package com.yutopia.batch.tasklet;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.jsoup.nodes.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

import com.yutopia.batch.config.BatchContextKeys;
import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.dao.FestivalDao;
import com.yutopia.batch.dao.TravelNewsDao;
import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.domain.TravelNews;
import com.yutopia.batch.pdf.BriefingHtmlRenderer;
import com.yutopia.batch.pdf.BriefingReportModel;
import com.yutopia.batch.pdf.PdfGenerator;

/**
 * Step 4 — PDF 리포트 자동 생성 (F904).
 * 앞 Step 들이 Job ExecutionContext 로 넘긴 수집 건수·AI 모드·헤드라인과 DB 의 요약 결과를 합쳐 문서화한다.
 */
@Component
public class GenerateReportTasklet implements Tasklet {
    private static final Logger log = LoggerFactory.getLogger(GenerateReportTasklet.class);
    private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm");

    private final BriefingProperties properties;
    private final TravelNewsDao newsDao;
    private final FestivalDao festivalDao;
    private final BriefingHtmlRenderer renderer;
    private final PdfGenerator pdfGenerator;

    public GenerateReportTasklet(BriefingProperties properties, TravelNewsDao newsDao, FestivalDao festivalDao,
            BriefingHtmlRenderer renderer, PdfGenerator pdfGenerator) {
        this.properties = properties;
        this.newsDao = newsDao;
        this.festivalDao = festivalDao;
        this.renderer = renderer;
        this.pdfGenerator = pdfGenerator;
    }

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) throws Exception {
        StepExecution stepExecution = chunkContext.getStepContext().getStepExecution();
        ExecutionContext job = stepExecution.getJobExecution().getExecutionContext();

        LocalDateTime now = LocalDateTime.now(properties.zone());
        int lookback = properties.collect().lookbackHours();
        LocalDate today = now.toLocalDate();
        List<TravelNews> news = newsDao.findForReport(now.minusHours(lookback), properties.report().newsLimit());
        List<Festival> festivals = festivalDao.findOverlapping(today, today.plusDays(properties.festival().daysAhead()),
                properties.festival().reportLimit());

        BriefingReportModel model = new BriefingReportModel(
                now,
                stepExecution.getJobExecution().getId(),
                lookback,
                job.getString(BatchContextKeys.BRIEFING_HEADLINE, "헤드라인을 생성하지 못했습니다."),
                job.getString(BatchContextKeys.AI_MODE, "-"),
                job.getInt(BatchContextKeys.NEWS_FETCHED, 0),
                job.getInt(BatchContextKeys.NEWS_SAVED, 0),
                job.getInt(BatchContextKeys.AI_DONE, 0),
                job.getInt(BatchContextKeys.AI_FALLBACK, 0),
                news,
                festivals,
                sourceNames(),
                warnings(job));

        Document html = renderer.render(model);
        Path dir = Path.of(properties.report().outputDir());
        String baseName = "travel-briefing-" + now.format(FILE_TS);
        Path pdf = pdfGenerator.write(html, dir.resolve(baseName + ".pdf")).toAbsolutePath().normalize();
        if (properties.report().writeHtml()) {
            Files.writeString(dir.resolve(baseName + ".html"), html.outerHtml(), StandardCharsets.UTF_8);
        }
        contribution.incrementWriteCount(1);
        log.info("[리포트] 기사 {}건 · 축제 {}건 → {}", news.size(), festivals.size(), pdf);

        ExecutionContext ctx = stepExecution.getExecutionContext();
        ctx.putString(BatchContextKeys.REPORT_PDF_PATH, pdf.toString());
        ctx.putInt(BatchContextKeys.REPORT_NEWS_COUNT, news.size());
        return RepeatStatus.FINISHED;
    }

    private List<String> sourceNames() {
        List<String> names = new ArrayList<>(properties.sources().stream()
                .filter(BriefingProperties.Source::enabled).map(BriefingProperties.Source::name).toList());
        if (properties.festival().enabled() && properties.festival().hasServiceKey()) {
            names.add("한국관광공사 TourAPI(행사정보)");
        }
        return names;
    }

    /** 앞 Step 들이 넘긴 부분 실패 정보를 사람이 읽을 경고 문구로 바꾼다(리포트·실행 이력 공용). */
    public static List<String> warnings(ExecutionContext job) {
        List<String> warnings = new ArrayList<>();
        String sourceErrors = job.getString(BatchContextKeys.NEWS_SOURCE_ERRORS, "");
        if (!sourceErrors.isBlank()) {
            warnings.add("일부 뉴스 소스 수집 실패: " + sourceErrors);
        }
        String festival = job.getString(BatchContextKeys.FESTIVAL_STATUS, "SKIPPED");
        if (festival.startsWith("FAILED")) {
            warnings.add("축제 정보 갱신 실패(이전 수집분 표시): " + festival.substring("FAILED".length()).replaceFirst("^:\\s*", ""));
        }
        return warnings;
    }
}
