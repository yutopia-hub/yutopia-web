package com.yutopia.batch.ai;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import com.yutopia.batch.collect.NewsCleaner;
import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.domain.ContentLevel;
import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.domain.NewsCategory;
import com.yutopia.batch.domain.NewsSummary;
import com.yutopia.batch.domain.SummaryStatus;
import com.yutopia.batch.domain.TravelNews;

/**
 * AI 요약 오케스트레이션(F903).
 * <ul>
 * <li>기사별 재시도(maxAttempts) + 선형 백오프</li>
 * <li>최종 실패 시 규칙 기반 요약으로 대체(FALLBACK)하고 오류를 기록 → 다음 실행에서 maxRuns 까지 재시도</li>
 * <li>연속 실패가 임계치에 도달하면 이번 실행에서는 AI 호출을 멈춤(서킷 브레이커: 한도 초과·장애 시 비용/시간 낭비 방지)</li>
 * <li>인증·권한 오류(401/403)는 재시도해도 소용없으므로 즉시 서킷을 연다</li>
 * <li>응답 검증: 빈 요약 거부, 분류를 허용 목록으로 정규화, 길이 제한</li>
 * </ul>
 * 한 번의 배치 실행 동안만 상태를 갖도록 {@link #newRun()} 으로 실행 단위 객체를 만든다.
 */
@Service
public class NewsSummaryService {
    private static final Logger log = LoggerFactory.getLogger(NewsSummaryService.class);

    private final Optional<SummaryClient> client;
    private final RuleBasedSummarizer fallback;
    private final BriefingProperties.Ai settings;

    public NewsSummaryService(ObjectProvider<SummaryClient> client, RuleBasedSummarizer fallback,
            BriefingProperties properties) {
        this.client = Optional.ofNullable(client.getIfAvailable());
        this.fallback = fallback;
        this.settings = properties.ai();
    }

    public boolean aiEnabled() {
        return client.isPresent();
    }

    public String mode() {
        return client.map(SummaryClient::modelName).orElse("규칙 기반(AI 비활성화)");
    }

    public Run newRun() {
        return new Run();
    }

    /** 배치 1회 실행 범위의 요약기. 서킷 브레이커 상태를 실행마다 초기화한다. */
    public final class Run {
        private int consecutiveFailures;
        private boolean circuitOpen;
        private int aiItems;

        public boolean circuitOpen() {
            return circuitOpen;
        }

        /** news 의 요약 필드를 채운다. AI 성공 시 DONE, 그 외 FALLBACK. */
        public SummaryStatus summarize(TravelNews news, LocalDateTime now) {
            if (client.isEmpty()) {
                apply(news, fallback.summarize(news), SummaryStatus.FALLBACK, now);
                news.setAiError("AI 비활성화(ai 프로필 미사용)");
                return SummaryStatus.FALLBACK;
            }
            if (circuitOpen) {
                apply(news, fallback.summarize(news), SummaryStatus.FALLBACK, now);
                news.setAiError("연속 실패로 이번 실행의 AI 호출 중단");
                return SummaryStatus.FALLBACK;
            }
            if (aiItems >= settings.maxItemsPerRun()) {
                // 비용 상한. 리포트에서 빠지지 않게 규칙 기반으로 채우고, 시도 횟수는 늘리지 않아 다음 실행에서 AI 로 다시 요약한다.
                apply(news, fallback.summarize(news), SummaryStatus.FALLBACK, now);
                news.setAiError("실행당 AI 요약 상한(" + settings.maxItemsPerRun() + "건) 초과 - 다음 실행에서 재시도");
                return SummaryStatus.FALLBACK;
            }
            aiItems++;

            RuntimeException last = null;
            for (int attempt = 1; attempt <= settings.maxAttempts(); attempt++) {
                try {
                    NewsSummary summary = validate(client.get().summarize(news));
                    apply(news, summary, SummaryStatus.DONE, now);
                    news.setAiAttempts(news.getAiAttempts() + 1);
                    news.setAiError(null);
                    consecutiveFailures = 0;
                    return SummaryStatus.DONE;
                } catch (RuntimeException e) {
                    last = e;
                    log.warn("AI 요약 실패 newsId={} 시도 {}/{}: {}", news.getNewsId(), attempt, settings.maxAttempts(),
                            e.toString());
                    if (isAuthFailure(e)) {
                        circuitOpen = true;
                        log.error("AI 인증/권한 오류 - 키를 확인하세요. 이번 실행의 AI 호출을 중단합니다.");
                        break;
                    }
                    if (attempt < settings.maxAttempts()) {
                        sleep(settings.backoffMs() * attempt);
                    }
                }
            }
            consecutiveFailures++;
            if (consecutiveFailures >= settings.circuitBreakerThreshold()) {
                circuitOpen = true;
                log.error("AI 연속 실패 {}회 - 이번 실행의 남은 기사는 규칙 기반으로 요약합니다.", consecutiveFailures);
            }
            apply(news, fallback.summarize(news), SummaryStatus.FALLBACK, now);
            news.setAiAttempts(news.getAiAttempts() + 1);
            news.setAiError(NewsCleaner.clip(describe(last), 500));
            return SummaryStatus.FALLBACK;
        }

        public String headline(List<TravelNews> news, List<Festival> festivals, int lookbackHours) {
            if (client.isPresent() && !circuitOpen && !news.isEmpty()) {
                for (int attempt = 1; attempt <= settings.maxAttempts(); attempt++) {
                    try {
                        String text = client.get().writeHeadline(news, festivals);
                        if (text != null && !text.isBlank()) {
                            return NewsCleaner.clip(text.trim(), 600);
                        }
                        throw new IllegalStateException("빈 헤드라인 응답");
                    } catch (RuntimeException e) {
                        log.warn("AI 헤드라인 생성 실패 시도 {}/{}: {}", attempt, settings.maxAttempts(), e.toString());
                        if (attempt < settings.maxAttempts()) {
                            sleep(settings.backoffMs() * attempt);
                        }
                    }
                }
            }
            return fallback.headline(news, festivals, lookbackHours);
        }
    }

    /** 키 오류·권한 없음은 일시적 장애가 아니다. SDK 예외 이름 또는 HTTP 상태 코드로 판별한다. */
    static boolean isAuthFailure(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            String name = t.getClass().getSimpleName();
            String message = t.getMessage() == null ? "" : t.getMessage();
            if (name.contains("Unauthorized") || name.contains("PermissionDenied")
                    || message.startsWith("401") || message.startsWith("403")) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    static NewsSummary validate(NewsSummary summary) {
        if (summary == null || summary.summaryKo() == null || summary.summaryKo().isBlank()) {
            throw new IllegalStateException("AI 응답에 요약(summaryKo)이 없습니다.");
        }
        return summary;
    }

    private static void apply(TravelNews news, NewsSummary summary, SummaryStatus status, LocalDateTime now) {
        news.setSummaryStatus(status);
        String summaryKo = summary.summaryKo().trim();
        if (status == SummaryStatus.DONE && news.getContentLevel() == ContentLevel.TITLE_ONLY
                && !summaryKo.contains(BriefingPrompts.TITLE_ONLY_MARK)) {
            summaryKo = summaryKo + " " + BriefingPrompts.TITLE_ONLY_MARK;
        }
        news.setSummaryKo(NewsCleaner.clip(summaryKo, 400));
        news.setTitleKo(NewsCleaner.clip(blankToNull(summary.titleKo()), 300));
        news.setTitleEn(NewsCleaner.clip(blankToNull(summary.titleEn()), 300));
        news.setCategory(NewsCategory.normalizeLabel(summary.category()));
        List<String> keywords = summary.keywords() == null ? List.of() : summary.keywords();
        news.setKeywords(NewsCleaner.clip(String.join(",", keywords.stream()
                .filter(k -> k != null && !k.isBlank()).map(String::trim).limit(3).toList()), 300));
        news.setSummarizedAt(now);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String describe(Throwable e) {
        if (e == null) {
            return "알 수 없는 오류";
        }
        String message = e.getMessage();
        return e.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }

    private static void sleep(long ms) {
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
