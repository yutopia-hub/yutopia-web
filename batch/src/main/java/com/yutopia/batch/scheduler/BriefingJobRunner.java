package com.yutopia.batch.scheduler;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.stereotype.Component;

import com.yutopia.batch.config.BriefingProperties;

/**
 * Job 실행 진입점. 스케줄러·시작 시 실행이 모두 여기를 거친다.
 * <ul>
 * <li>runAt(실행 시각) 을 식별 파라미터로 넣어 매 실행이 새 JobInstance 가 되게 한다.</li>
 * <li>trigger(SCHEDULED/STARTUP) 는 비식별 파라미터로 기록만 한다.</li>
 * <li>이전 실행이 끝나지 않았으면 이번 실행을 건너뛴다(같은 JVM 내 중복 실행 방지).</li>
 * </ul>
 */
@Component
public class BriefingJobRunner {
    private static final Logger log = LoggerFactory.getLogger(BriefingJobRunner.class);

    private final JobOperator jobOperator;
    private final Job travelBriefingJob;
    private final BriefingProperties properties;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public BriefingJobRunner(JobOperator jobOperator, Job travelBriefingJob, BriefingProperties properties) {
        this.jobOperator = jobOperator;
        this.travelBriefingJob = travelBriefingJob;
        this.properties = properties;
    }

    public Optional<JobExecution> run(String trigger) {
        if (!running.compareAndSet(false, true)) {
            log.warn("이전 브리핑 배치가 아직 실행 중이라 이번 실행({})을 건너뜁니다.", trigger);
            return Optional.empty();
        }
        try {
            JobParameters params = new JobParametersBuilder()
                    .addLocalDateTime("runAt", LocalDateTime.now(properties.zone()))
                    .addString("trigger", trigger, false)
                    .toJobParameters();
            return Optional.of(jobOperator.start(travelBriefingJob, params));
        } catch (Exception e) {
            log.error("브리핑 배치를 시작하지 못했습니다({}): {}", trigger, e.toString(), e);
            return Optional.empty();
        } finally {
            running.set(false);
        }
    }
}
