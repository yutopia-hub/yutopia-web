package com.yutopia.batch.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.config.BriefingProperties.StartupRun;

/**
 * briefing.startup-run 설정에 따라 기동 직후 한 번 실행한다.
 * RUN_AND_EXIT 는 실행 결과에 맞는 종료 코드(성공 0, 실패 1)로 JVM 을 끝내므로 OS 스케줄러(cron 등)에서도 쓸 수 있다.
 */
@Component
public class StartupJobRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(StartupJobRunner.class);

    private final BriefingJobRunner runner;
    private final BriefingProperties properties;
    private final ConfigurableApplicationContext context;

    public StartupJobRunner(BriefingJobRunner runner, BriefingProperties properties,
            ConfigurableApplicationContext context) {
        this.runner = runner;
        this.properties = properties;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        StartupRun mode = properties.startupRun();
        if (mode == StartupRun.NONE) {
            log.info("브리핑 배치 대기 중 - 스케줄에 따라 실행됩니다. 즉시 실행: --briefing.startup-run=run-and-exit");
            return;
        }
        boolean ok = runner.run("STARTUP")
                .map(JobExecution::getStatus)
                .filter(status -> status == BatchStatus.COMPLETED)
                .isPresent();
        if (mode == StartupRun.RUN_AND_EXIT) {
            int code = ok ? 0 : 1;
            log.info("1회 실행 모드 종료 (exit code {})", code);
            System.exit(SpringApplication.exit(context, () -> code));
        }
    }
}
