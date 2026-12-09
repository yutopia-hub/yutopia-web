package com.yutopia.batch;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import com.yutopia.batch.support.FixtureHttpFetcher;
import com.yutopia.batch.support.StubSummaryClient;

/** F905: 사용자 요청 없이 cron 시각에 배치가 실행되는지 확인한다(테스트에서는 매초 실행). */
@SpringBootTest
@TestPropertySource(locations = "classpath:briefing-test.properties", properties = {
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.url=jdbc:h2:mem:scheduler;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "briefing.schedule.enabled=true",
        "briefing.schedule.cron=* * * * * *" })
@DirtiesContext // 컨텍스트를 닫아 스케줄러가 다른 테스트 중에 계속 돌지 않게 한다
class BriefingSchedulerTest {

    @TestConfiguration
    static class Stubs {
        @Bean
        @Primary
        FixtureHttpFetcher fixtureHttpFetcher() {
            return new FixtureHttpFetcher();
        }

        @Bean
        StubSummaryClient stubSummaryClient() {
            return new StubSummaryClient();
        }
    }

    @Autowired JdbcTemplate jdbc;

    @Test
    void cron_시각이_되면_자동으로_Job을_실행한다() throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(20));
        int completed = 0;
        while (Instant.now().isBefore(deadline) && completed == 0) {
            Thread.sleep(200);
            completed = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM briefing_report WHERE trigger_type = 'SCHEDULED' AND status = 'COMPLETED'",
                    Integer.class);
        }
        assertThat(completed).isPositive();
    }
}
