package com.yutopia.batch.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import com.yutopia.batch.collect.NewsCleaner;
import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.domain.ContentLevel;
import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.domain.NewsSummary;
import com.yutopia.batch.domain.SummaryStatus;
import com.yutopia.batch.domain.TravelNews;
import com.yutopia.batch.support.TestProperties;

class NewsSummaryServiceTest {
    private final BriefingProperties properties = TestProperties.create();
    private final RuleBasedSummarizer fallback = new RuleBasedSummarizer(new NewsCleaner(properties));
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 9, 7, 0);

    @Test
    void AI가_없으면_규칙기반으로_요약하고_시도횟수를_늘리지_않는다() {
        NewsSummaryService service = service(null);
        TravelNews news = news("제주 호텔 숙박 특가", "연말 제주 호텔이 숙박 특가를 내놨다. 예약은 다음 주부터다. 세 번째 문장이다.");

        SummaryStatus status = service.newRun().summarize(news, now);

        assertThat(service.aiEnabled()).isFalse();
        assertThat(status).isEqualTo(SummaryStatus.FALLBACK);
        assertThat(news.getSummaryKo()).startsWith("연말 제주 호텔이 숙박 특가를 내놨다.");
        assertThat(news.getCategory()).isEqualTo("숙박·여행업계");
        assertThat(news.getKeywords()).isEqualTo("호텔,숙박");
        assertThat(news.getAiAttempts()).isZero();
        assertThat(news.getAiError()).contains("AI 비활성화");
    }

    @Test
    void 일시적_실패는_재시도로_성공하고_응답을_정규화한다() {
        AtomicInteger calls = new AtomicInteger();
        NewsSummaryService service = service(new FakeClient() {
            @Override
            public NewsSummary summarize(TravelNews news) {
                if (calls.incrementAndGet() == 1) {
                    throw new RuntimeException("429 Too Many Requests");
                }
                return new NewsSummary(" 번역 제목 ", "", " 요약입니다. ", "목록에 없는 분류",
                        List.of("a", " ", "b", "c", "d"));
            }
        });
        TravelNews news = news("Busan festival", null);

        SummaryStatus status = service.newRun().summarize(news, now);

        assertThat(status).isEqualTo(SummaryStatus.DONE);
        assertThat(calls.get()).isEqualTo(2);
        assertThat(news.getTitleKo()).isEqualTo("번역 제목");
        assertThat(news.getTitleEn()).isNull();
        assertThat(news.getSummaryKo()).isEqualTo("요약입니다. (제목 기준 요약)");
        assertThat(news.getCategory()).isEqualTo("기타");
        assertThat(news.getKeywords()).isEqualTo("a,b,c");
        assertThat(news.getAiAttempts()).isEqualTo(1);
        assertThat(news.getAiError()).isNull();
    }

    @Test
    void 빈_요약은_실패로_보고_제목만_있으면_그렇게_표시한다() {
        NewsSummaryService service = service(new FakeClient() {
            @Override
            public NewsSummary summarize(TravelNews news) {
                return new NewsSummary("t", "t", " ", "축제·행사", List.of());
            }
        });
        TravelNews news = news("서울 빛 축제 개막", null);

        SummaryStatus status = service.newRun().summarize(news, now);

        assertThat(status).isEqualTo(SummaryStatus.FALLBACK);
        assertThat(news.getSummaryKo()).isEqualTo("서울 빛 축제 개막 (제목 기준, 본문 미제공)");
        assertThat(news.getCategory()).isEqualTo("축제·행사");
        assertThat(news.getAiError()).contains("summaryKo");
        assertThat(news.getAiAttempts()).isEqualTo(1);
    }

    @Test
    void 연속_실패가_임계치에_도달하면_남은_기사는_AI를_호출하지_않는다() {
        AtomicInteger calls = new AtomicInteger();
        NewsSummaryService service = service(new FakeClient() {
            @Override
            public NewsSummary summarize(TravelNews news) {
                calls.incrementAndGet();
                throw new RuntimeException("503 Service Unavailable");
            }
        });
        NewsSummaryService.Run run = service.newRun();

        for (int i = 0; i < 5; i++) {
            run.summarize(news("여행 소식 " + i, null), now);
        }

        assertThat(calls.get()).isEqualTo(3 * 2);
        assertThat(run.circuitOpen()).isTrue();
        assertThat(service.newRun().circuitOpen()).isFalse();
    }

    @Test
    void 인증_오류는_재시도하지_않고_즉시_서킷을_연다() {
        AtomicInteger calls = new AtomicInteger();
        NewsSummaryService service = service(new FakeClient() {
            @Override
            public NewsSummary summarize(TravelNews news) {
                calls.incrementAndGet();
                throw new IllegalStateException("wrapped", new RuntimeException("401: Incorrect API key provided"));
            }
        });
        NewsSummaryService.Run run = service.newRun();

        run.summarize(news("여행 소식 1", null), now);
        run.summarize(news("여행 소식 2", null), now);

        assertThat(calls.get()).isEqualTo(1);
        assertThat(run.circuitOpen()).isTrue();
        assertThat(NewsSummaryService.isAuthFailure(new RuntimeException("429 Too Many Requests"))).isFalse();
    }

    @Test
    void 헤드라인은_AI실패시_규칙기반_문장으로_대체한다() {
        NewsSummaryService service = service(new FakeClient() {
            @Override
            public String writeHeadline(List<TravelNews> news, List<Festival> festivals) {
                throw new RuntimeException("timeout");
            }
        });
        TravelNews a = news("축제 A", null);
        a.setCategory("축제·행사");
        a.setKeywords("겨울,축제");
        TravelNews b = news("호텔 B", null);
        b.setCategory("숙박·여행업계");
        b.setKeywords("겨울");

        String headline = service.newRun().headline(List.of(a, b), List.of(new Festival()), 48);

        assertThat(headline).isEqualTo("최근 48시간 동안 정리한 여행 소식 2건 중 '축제·행사' 소식이 1건으로 가장 많았습니다."
                + " 주요 키워드는 겨울, 축제입니다. 진행 중이거나 다가오는 축제 1건도 함께 확인해 보세요.");
    }

    private NewsSummaryService service(SummaryClient client) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        if (client != null) {
            beans.addBean("client", client);
        }
        return new NewsSummaryService(beans.getBeanProvider(SummaryClient.class), fallback, properties);
    }

    @Test
    void 제목만_있는_기사의_AI_요약에는_제목기준_표시를_보장한다() {
        NewsSummaryService service = service(new FakeClient() {
            @Override
            public NewsSummary summarize(TravelNews news) {
                String summary = news.getTitle().startsWith("이미") ? "이미 표시함 (제목 기준 요약)" : "요약문.";
                return new NewsSummary(null, null, summary, "축제·행사", List.of());
            }
        });
        TravelNews titleOnly = news("서울 빛 축제 개막", null);
        TravelNews marked = news("이미 표시된 기사", null);
        TravelNews snippet = news("부산 불꽃 축제", "부산 불꽃 축제가 열린다.");

        NewsSummaryService.Run run = service.newRun();
        run.summarize(titleOnly, now);
        run.summarize(marked, now);
        run.summarize(snippet, now);

        assertThat(titleOnly.getSummaryKo()).isEqualTo("요약문. (제목 기준 요약)");
        assertThat(marked.getSummaryKo()).isEqualTo("이미 표시함 (제목 기준 요약)");
        assertThat(snippet.getSummaryKo()).isEqualTo("요약문.");
    }

    @Test
    void 실행당_AI_상한을_넘은_기사는_규칙기반으로_채우고_다음_실행에서_재시도한다() {
        AtomicInteger calls = new AtomicInteger();
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("client", new FakeClient() {
            @Override
            public NewsSummary summarize(TravelNews news) {
                calls.incrementAndGet();
                return new NewsSummary(null, null, "AI 요약.", "축제·행사", List.of());
            }
        });
        NewsSummaryService service = new NewsSummaryService(beans.getBeanProvider(SummaryClient.class), fallback,
                TestProperties.create(new BriefingProperties.Ai(2, 2, 3, 0, 3)));
        List<TravelNews> items = List.of(news("축제 1", "본문 1."), news("축제 2", "본문 2."), news("축제 3", "본문 3."));

        NewsSummaryService.Run run = service.newRun();
        List<SummaryStatus> statuses = items.stream().map(n -> run.summarize(n, now)).toList();

        assertThat(calls.get()).isEqualTo(2);
        assertThat(statuses).containsExactly(SummaryStatus.DONE, SummaryStatus.DONE, SummaryStatus.FALLBACK);
        TravelNews over = items.get(2);
        assertThat(over.getSummaryKo()).isNotBlank();
        assertThat(over.getAiAttempts()).isZero();
        assertThat(over.getAiError()).contains("상한");
        assertThat(run.circuitOpen()).isFalse();
    }

    private static TravelNews news(String title, String description) {
        TravelNews news = new TravelNews();
        news.setNewsId(1L);
        news.setTitle(title);
        news.setLanguage("ko");
        news.setPublisher("테스트");
        news.setDescription(description);
        news.setContentLevel(description == null ? ContentLevel.TITLE_ONLY : ContentLevel.SNIPPET);
        return news;
    }

    private static class FakeClient implements SummaryClient {
        @Override
        public String modelName() {
            return "fake";
        }

        @Override
        public NewsSummary summarize(TravelNews news) {
            return new NewsSummary(news.getTitle(), null, "요약", "기타", List.of());
        }

        @Override
        public String writeHeadline(List<TravelNews> news, List<Festival> festivals) {
            return "헤드라인";
        }
    }
}
