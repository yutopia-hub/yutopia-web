package com.yutopia.batch.config;

import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.listener.ExecutionContextPromotionListener;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.support.transaction.ResourcelessTransactionManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import com.yutopia.batch.listener.BriefingJobListener;
import com.yutopia.batch.tasklet.CollectFestivalTasklet;
import com.yutopia.batch.tasklet.CollectNewsTasklet;
import com.yutopia.batch.tasklet.GenerateReportTasklet;
import com.yutopia.batch.tasklet.SummarizeNewsTasklet;

/**
 * travelBriefingJob 정의.
 *
 * <pre>
 * collectNewsStep ─▶ collectFestivalStep ─▶ summarizeNewsStep ─▶ generateReportStep
 *   (RSS·Jsoup)        (TourAPI·선택)          (Spring AI)            (openhtmltopdf)
 * </pre>
 *
 * 각 Step 은 Tasklet 하나로 구성하고, Step ExecutionContext 에 기록한 값을
 * ExecutionContextPromotionListener 로 Job ExecutionContext 에 승격해 다음 Step 에 전달한다.
 *
 * Tasklet 은 외부 HTTP·AI 호출이 길어 하나의 DB 트랜잭션으로 묶지 않는다(ResourcelessTransactionManager).
 * 대신 INSERT IGNORE/UPSERT 와 상태 컬럼으로 멱등성을 보장해, 재실행해도 중복 없이 이어서 처리된다.
 */
@Configuration(proxyBeanMethods = false)
public class BriefingJobConfig {
    public static final String JOB_NAME = "travelBriefingJob";

    private final PlatformTransactionManager stepTransactionManager = new ResourcelessTransactionManager();

    @Bean
    public Job travelBriefingJob(JobRepository jobRepository, Step collectNewsStep, Step collectFestivalStep,
            Step summarizeNewsStep, Step generateReportStep, BriefingJobListener listener) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .listener(listener)
                .start(collectNewsStep)
                .next(collectFestivalStep)
                .next(summarizeNewsStep)
                .next(generateReportStep)
                .build();
    }

    @Bean
    public Step collectNewsStep(JobRepository jobRepository, CollectNewsTasklet tasklet) {
        return new StepBuilder("collectNewsStep", jobRepository)
                .tasklet(tasklet, stepTransactionManager)
                .listener(promote(BatchContextKeys.COLLECT_NEWS_KEYS))
                .build();
    }

    @Bean
    public Step collectFestivalStep(JobRepository jobRepository, CollectFestivalTasklet tasklet) {
        return new StepBuilder("collectFestivalStep", jobRepository)
                .tasklet(tasklet, stepTransactionManager)
                .listener(promote(BatchContextKeys.COLLECT_FESTIVAL_KEYS))
                .build();
    }

    @Bean
    public Step summarizeNewsStep(JobRepository jobRepository, SummarizeNewsTasklet tasklet) {
        return new StepBuilder("summarizeNewsStep", jobRepository)
                .tasklet(tasklet, stepTransactionManager)
                .listener(promote(BatchContextKeys.SUMMARIZE_KEYS))
                .build();
    }

    @Bean
    public Step generateReportStep(JobRepository jobRepository, GenerateReportTasklet tasklet) {
        return new StepBuilder("generateReportStep", jobRepository)
                .tasklet(tasklet, stepTransactionManager)
                .listener(promote(BatchContextKeys.REPORT_KEYS))
                .build();
    }

    private static ExecutionContextPromotionListener promote(String... keys) {
        ExecutionContextPromotionListener listener = new ExecutionContextPromotionListener();
        listener.setKeys(keys);
        listener.setStrict(false);
        return listener;
    }
}
