package com.yutopia.batch;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import com.yutopia.batch.collect.HttpFetcher;
import com.yutopia.batch.config.BatchContextKeys;
import com.yutopia.batch.scheduler.BriefingJobRunner;
import com.yutopia.batch.support.FixtureHttpFetcher;
import com.yutopia.batch.support.StubSummaryClient;

/**
 * travelBriefingJob 전체(4 Step)를 실제 Spring Batch·MyBatis·PDF 렌더러로 실행한다.
 * 외부 의존만 대역으로 바꾼다: HTTP → fixture, 생성형 AI → stub, MySQL → H2(MySQL 모드).
 */
@SpringBootTest
@TestPropertySource(locations = "classpath:briefing-test.properties")
class BriefingJobIntegrationTest {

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

    @Autowired BriefingJobRunner runner;
    @Autowired JdbcTemplate jdbc;
    @Autowired FixtureHttpFetcher http;
    @Autowired StubSummaryClient ai;
    @Autowired HttpFetcher activeFetcher;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM briefing_news");
        jdbc.update("DELETE FROM briefing_festival");
        jdbc.update("DELETE FROM briefing_report");
        http.reset();
        ai.reset();
    }

    @Test
    void 수집부터_PDF까지_한번에_실행하고_결과를_저장한다() throws Exception {
        assertThat(activeFetcher).isSameAs(http);

        JobExecution execution = runner.run("TEST").orElseThrow();

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(execution.getStepExecutions()).extracting(s -> s.getStepName())
                .containsExactly("collectNewsStep", "collectFestivalStep", "summarizeNewsStep", "generateReportStep");

        // ── 수집·가공(F901/F902): 오래된 기사, 키워드 없는 기사, 같은 사건 다른 언론사 기사, 중복 링크 제외
        List<Map<String, Object>> news = jdbc.queryForList(
                "SELECT source_code, publisher, title, content_level, content, summary_status, category, title_ko, "
                        + "ai_attempts, ai_error FROM briefing_news ORDER BY news_id");
        assertThat(news).extracting(r -> r.get("title")).containsExactlyInAnyOrder(
                "강릉 겨울 바다 여행지 인기",
                "지역 관광 쿠폰 실패 사례 점검",
                "Seoul sees record winter tourists & new night tours",
                "겨울 눈꽃 축제 이번 주말 개막",
                "호텔 업계 연말 특가");
        Map<String, Object> gangneung = row(news, "강릉 겨울 바다 여행지 인기");
        assertThat(gangneung.get("publisher")).isEqualTo("테스트여행신문");
        assertThat(gangneung.get("content_level")).isEqualTo("TITLE_ONLY");

        Map<String, Object> festival = row(news, "겨울 눈꽃 축제 이번 주말 개막");
        assertThat(festival.get("content_level")).isEqualTo("BODY");
        assertThat((String) festival.get("content"))
                .startsWith("겨울 '눈꽃 축제'가 이번 주말 강원 평창에서 개막한다.")
                .doesNotContain("tracking", "테스트뉴스", "gildong@example.com");

        // ── AI 요약·번역(F903): 성공은 DONE, 실패는 규칙 기반 FALLBACK + 오류 기록, 분류 정규화
        assertThat(festival.get("summary_status")).isEqualTo("DONE");
        assertThat(festival.get("category")).isEqualTo("축제·행사");
        assertThat(row(news, "호텔 업계 연말 특가").get("category")).isEqualTo("기타");
        assertThat(row(news, "Seoul sees record winter tourists & new night tours").get("title_ko"))
                .isEqualTo("[번역] Seoul sees record winter tourists & new night tours");
        Map<String, Object> failed = row(news, "지역 관광 쿠폰 실패 사례 점검");
        assertThat(failed.get("summary_status")).isEqualTo("FALLBACK");
        assertThat(failed.get("ai_attempts")).isEqualTo(1);
        assertThat((String) failed.get("ai_error")).contains("stub AI 오류");

        // ── 공공 API 축제: 기간(오늘~14일)과 겹치는 2건만 저장, 좌표 0 은 null
        assertThat(jdbc.queryForList("SELECT title FROM briefing_festival ORDER BY start_date", String.class))
                .containsExactly("테스트 눈꽃축제", "테스트 빛 축제");
        assertThat(jdbc.queryForObject("SELECT lat FROM briefing_festival WHERE content_id='900002'", Double.class))
                .isNull();

        // ── Step 간 데이터 전달: 각 Step 의 값이 Job ExecutionContext 로 승격됨
        var ctx = execution.getExecutionContext();
        assertThat(ctx.getInt(BatchContextKeys.NEWS_SAVED)).isEqualTo(5);
        assertThat(ctx.getString(BatchContextKeys.FESTIVAL_STATUS)).isEqualTo("OK");
        assertThat(ctx.getInt(BatchContextKeys.AI_DONE)).isEqualTo(4);
        assertThat(ctx.getInt(BatchContextKeys.AI_FALLBACK)).isEqualTo(1);
        assertThat(ctx.getString(BatchContextKeys.BRIEFING_HEADLINE)).isEqualTo(StubSummaryClient.HEADLINE);

        // ── PDF(F904): 파일 생성 + 한글 폰트 임베드(텍스트 추출로 확인)
        Path pdf = Path.of(ctx.getString(BatchContextKeys.REPORT_PDF_PATH));
        assertThat(pdf).exists();
        try (PDDocument doc = PDDocument.load(pdf.toFile())) {
            String text = new PDFTextStripper().getText(doc);
            assertThat(text).contains("여행 데일리 브리핑", "겨울 눈꽃 축제 이번 주말 개막", "테스트 헤드라인",
                    "테스트 눈꽃축제", "진행 중");
        }
        assertThat(Files.readString(pdf.resolveSibling(pdf.getFileName().toString().replace(".pdf", ".html"))))
                .doesNotContain("<script>alert");

        // ── 실행 결과 저장(dao): briefing_report
        Map<String, Object> report = jdbc.queryForMap("SELECT * FROM briefing_report");
        assertThat(report.get("status")).isEqualTo("COMPLETED");
        assertThat(report.get("trigger_type")).isEqualTo("TEST");
        assertThat(report.get("news_saved")).isEqualTo(5);
        assertThat(report.get("festivals_saved")).isEqualTo(2);
        assertThat(report.get("ai_done")).isEqualTo(4);
        assertThat(report.get("pdf_path")).isEqualTo(pdf.toString());
        assertThat(report.get("finished_at")).isNotNull();

        // ── 데이터셋 CSV
        assertThat(Path.of(ctx.getString(BatchContextKeys.NEWS_DATASET_PATH))).exists();
    }

    @Test
    void 다시_실행하면_중복없이_실패한_요약만_AI로_재시도한다() {
        runner.run("TEST").orElseThrow();
        ai.reset();

        JobExecution second = runner.run("TEST").orElseThrow();

        assertThat(second.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(second.getExecutionContext().getInt(BatchContextKeys.NEWS_SAVED)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM briefing_news", Integer.class)).isEqualTo(5);
        // 실패했던 1건만 다시 시도(재시도 포함 2회) + 헤드라인 1회
        assertThat(ai.calls.get()).isEqualTo(3);
        assertThat(jdbc.queryForObject(
                "SELECT ai_attempts FROM briefing_news WHERE title = '지역 관광 쿠폰 실패 사례 점검'", Integer.class))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM briefing_report WHERE status='COMPLETED'", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void AI가_계속_실패하면_서킷을_열고_규칙기반으로_리포트를_완성한다() {
        ai.failAll = true;

        JobExecution execution = runner.run("TEST").orElseThrow();

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(execution.getExecutionContext().getInt(BatchContextKeys.AI_FALLBACK)).isEqualTo(5);
        // 기사당 2회 × 3건에서 서킷 차단 → 나머지 2건과 헤드라인은 호출하지 않음
        assertThat(ai.calls.get()).isEqualTo(6);
        assertThat(execution.getExecutionContext().getString(BatchContextKeys.BRIEFING_HEADLINE))
                .startsWith("최근 48시간 동안 정리한 여행 소식 5건");
        assertThat(Path.of(execution.getExecutionContext().getString(BatchContextKeys.REPORT_PDF_PATH))).exists();
    }

    @Test
    void 축제_API가_실패해도_Job은_완료되고_경고를_남긴다() {
        http.failFestival = true;

        JobExecution execution = runner.run("TEST").orElseThrow();

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(execution.getExecutionContext().getString(BatchContextKeys.FESTIVAL_STATUS)).startsWith("FAILED");
        assertThat(jdbc.queryForObject("SELECT warnings FROM briefing_report", String.class))
                .contains("축제 정보 갱신 실패");
    }

    @Test
    void 모든_뉴스_소스가_실패하면_Job이_실패하고_원인을_기록한다() {
        http.failAll = true;

        JobExecution execution = runner.run("TEST").orElseThrow();

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(execution.getStepExecutions()).hasSize(1);
        Map<String, Object> report = jdbc.queryForMap("SELECT status, error_message FROM briefing_report");
        assertThat(report.get("status")).isEqualTo("FAILED");
        assertThat((String) report.get("error_message")).contains("모든 수집 소스가 실패했습니다");
    }

    private static Map<String, Object> row(List<Map<String, Object>> rows, String title) {
        return rows.stream().filter(r -> title.equals(r.get("title"))).findFirst().orElseThrow();
    }
}
