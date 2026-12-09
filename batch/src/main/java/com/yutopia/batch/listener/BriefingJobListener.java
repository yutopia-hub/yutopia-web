package com.yutopia.batch.listener;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.listener.JobExecutionListener;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.stereotype.Component;

import com.yutopia.batch.collect.NewsCleaner;
import com.yutopia.batch.config.BatchContextKeys;
import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.dao.BriefingReportDao;
import com.yutopia.batch.domain.BriefingReport;
import com.yutopia.batch.tasklet.GenerateReportTasklet;

/**
 * 실행 결과를 briefing_report 에 저장한다(dao 패키지 요구사항: 배치 결과·실행 결과 저장).
 * 시작 시 STARTED 행을 만들고, 종료 시 Step 들이 넘긴 건수·헤드라인·PDF 경로·오류를 채운다.
 * Spring Batch 메타 테이블(BATCH_*)과 별개로, 서비스 관점에서 조회하기 쉬운 형태로 이력을 남긴다.
 */
@Component
public class BriefingJobListener implements JobExecutionListener {
    private static final Logger log = LoggerFactory.getLogger(BriefingJobListener.class);

    private final BriefingReportDao reportDao;
    private final BriefingProperties properties;

    public BriefingJobListener(BriefingReportDao reportDao, BriefingProperties properties) {
        this.reportDao = reportDao;
        this.properties = properties;
    }

    @Override
    public void beforeJob(JobExecution jobExecution) {
        LocalDateTime now = LocalDateTime.now(properties.zone());
        BriefingReport report = new BriefingReport();
        report.setJobExecutionId(jobExecution.getId());
        report.setTriggerType(jobExecution.getJobParameters().getString("trigger", "MANUAL"));
        report.setReportDate(now.toLocalDate());
        report.setStatus("STARTED");
        report.setStartedAt(now);
        reportDao.insert(report);
        jobExecution.getExecutionContext().putLong(BatchContextKeys.REPORT_ID, report.getReportId());
        log.info("===== travelBriefingJob 시작 (execution #{}, trigger={}) =====", jobExecution.getId(),
                report.getTriggerType());
    }

    @Override
    public void afterJob(JobExecution jobExecution) {
        ExecutionContext ctx = jobExecution.getExecutionContext();
        if (!ctx.containsKey(BatchContextKeys.REPORT_ID)) {
            return;
        }
        BriefingReport report = reportDao.findById(ctx.getLong(BatchContextKeys.REPORT_ID));
        if (report == null) {
            return;
        }
        report.setStatus(jobExecution.getStatus().name());
        report.setNewsFetched(ctx.getInt(BatchContextKeys.NEWS_FETCHED, 0));
        report.setNewsSaved(ctx.getInt(BatchContextKeys.NEWS_SAVED, 0));
        report.setFestivalsSaved(ctx.getInt(BatchContextKeys.FESTIVAL_SAVED, 0));
        report.setAiDone(ctx.getInt(BatchContextKeys.AI_DONE, 0));
        report.setAiFallback(ctx.getInt(BatchContextKeys.AI_FALLBACK, 0));
        report.setAiMode(NewsCleaner.clip(ctx.getString(BatchContextKeys.AI_MODE, null), 60));
        report.setHeadline(ctx.getString(BatchContextKeys.BRIEFING_HEADLINE, null));
        report.setPdfPath(NewsCleaner.clip(ctx.getString(BatchContextKeys.REPORT_PDF_PATH, null), 500));

        String warnings = String.join(" | ", GenerateReportTasklet.warnings(ctx));
        report.setWarnings(NewsCleaner.clip(warnings.isBlank() ? null : warnings, 1000));

        String errors = jobExecution.getAllFailureExceptions().stream()
                .map(e -> e.getClass().getSimpleName() + ": " + e.getMessage())
                .collect(Collectors.joining(" | "));
        report.setErrorMessage(NewsCleaner.clip(errors.isBlank() ? null : errors, 1000));
        report.setFinishedAt(LocalDateTime.now(properties.zone()));
        reportDao.update(report);

        log.info("===== travelBriefingJob 종료: {} | 수집 {} · 신규 {} · 축제 {} · AI {} · 대체 {} | PDF {} =====",
                report.getStatus(), report.getNewsFetched(), report.getNewsSaved(), report.getFestivalsSaved(),
                report.getAiDone(), report.getAiFallback(), report.getPdfPath());
        if (report.getErrorMessage() != null) {
            log.error("실패 원인: {}", report.getErrorMessage());
        }
    }
}
