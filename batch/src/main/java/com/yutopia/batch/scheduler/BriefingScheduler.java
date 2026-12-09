package com.yutopia.batch.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 주기 실행(F905). 사용자 요청 없이 cron 에 맞춰 배치를 실행한다.
 * 기본값은 매일 07:00(Asia/Seoul)이며 briefing.schedule.cron 으로 바꾼다.
 * briefing.schedule.enabled=false 면 스케줄 자체를 등록하지 않는다(테스트·1회 실행용).
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "briefing.schedule.enabled", havingValue = "true", matchIfMissing = true)
public class BriefingScheduler {
    private static final Logger log = LoggerFactory.getLogger(BriefingScheduler.class);

    private final BriefingJobRunner runner;

    public BriefingScheduler(BriefingJobRunner runner) {
        this.runner = runner;
    }

    @Scheduled(cron = "${briefing.schedule.cron:0 0 7 * * *}", zone = "${briefing.zone:Asia/Seoul}")
    public void runOnSchedule() {
        log.info("[스케줄러] 정해진 시각이 되어 브리핑 배치를 실행합니다.");
        runner.run("SCHEDULED");
    }
}
