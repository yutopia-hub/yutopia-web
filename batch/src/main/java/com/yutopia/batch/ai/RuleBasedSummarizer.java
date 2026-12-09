package com.yutopia.batch.ai;

import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.yutopia.batch.collect.NewsCleaner;
import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.domain.NewsCategory;
import com.yutopia.batch.domain.NewsSummary;
import com.yutopia.batch.domain.TravelNews;

/**
 * AI 를 쓸 수 없을 때(비활성화·호출 실패·서킷 차단)의 대체 요약.
 * 추출 요약(앞 문장)과 키워드 규칙 분류만 하므로 번역은 하지 않는다. 리포트에 '규칙 기반'으로 표시된다.
 */
@Component
public class RuleBasedSummarizer {
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?])\\s+");
    private static final int MAX_SUMMARY = 220;

    private final NewsCleaner cleaner;

    public RuleBasedSummarizer(NewsCleaner cleaner) {
        this.cleaner = cleaner;
    }

    public NewsSummary summarize(TravelNews news) {
        String text = news.bestText();
        String summary;
        if (text == null) {
            summary = news.getTitle() + " (제목 기준, 본문 미제공)";
        } else {
            StringBuilder sb = new StringBuilder();
            for (String sentence : SENTENCE_END.split(text)) {
                if (sb.length() + sentence.length() > MAX_SUMMARY && sb.length() > 0) {
                    break;
                }
                sb.append(sb.length() == 0 ? "" : " ").append(sentence);
                if (sb.length() >= MAX_SUMMARY / 2) {
                    break;
                }
            }
            summary = NewsCleaner.clip(sb.toString(), MAX_SUMMARY);
        }
        String all = news.getTitle() + " " + (text == null ? "" : text);
        List<String> keywords = cleaner.keywordHits(all).stream().limit(3).toList();
        return new NewsSummary(
                news.getTitle(),
                news.isForeign() ? news.getTitle() : null,
                summary,
                classify(all).label(),
                keywords);
    }

    /** 힌트 단어가 가장 많이 등장한 분류. 동률이면 enum 선언 순서. */
    public NewsCategory classify(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return Arrays.stream(NewsCategory.values())
                .filter(c -> c != NewsCategory.ETC)
                .map(c -> Map.entry(c, c.hints().stream().filter(lower::contains).count()))
                .filter(e -> e.getValue() > 0)
                .max(Comparator.comparingLong((Map.Entry<NewsCategory, Long> e) -> e.getValue())
                        .thenComparing(e -> -e.getKey().ordinal()))
                .map(Map.Entry::getKey)
                .orElse(NewsCategory.ETC);
    }

    public String headline(List<TravelNews> news, List<Festival> festivals, int lookbackHours) {
        if (news.isEmpty()) {
            return "최근 " + lookbackHours + "시간 동안 새로 요약된 여행 소식이 없습니다."
                    + (festivals.isEmpty() ? "" : " 진행 중이거나 다가오는 축제 " + festivals.size() + "건을 정리했습니다.");
        }
        Map<String, Long> byCategory = news.stream()
                .collect(Collectors.groupingBy(n -> n.getCategory() == null ? NewsCategory.ETC.label() : n.getCategory(),
                        LinkedHashMap::new, Collectors.counting()));
        Map.Entry<String, Long> top = byCategory.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow();
        String keywords = topKeywords(news, 3).stream().collect(Collectors.joining(", "));
        StringBuilder sb = new StringBuilder()
                .append("최근 ").append(lookbackHours).append("시간 동안 정리한 여행 소식 ").append(news.size())
                .append("건 중 '").append(top.getKey()).append("' 소식이 ").append(top.getValue()).append("건으로 가장 많았습니다.");
        if (!keywords.isEmpty()) {
            sb.append(" 주요 키워드는 ").append(keywords).append("입니다.");
        }
        Optional.of(festivals).filter(f -> !f.isEmpty())
                .ifPresent(f -> sb.append(" 진행 중이거나 다가오는 축제 ").append(f.size()).append("건도 함께 확인해 보세요."));
        return sb.toString();
    }

    public static List<String> topKeywords(List<TravelNews> news, int limit) {
        return news.stream()
                .map(TravelNews::getKeywords)
                .filter(k -> k != null && !k.isBlank())
                .flatMap(k -> Arrays.stream(k.split(",")))
                .map(String::trim)
                .filter(k -> !k.isEmpty())
                .collect(Collectors.groupingBy(Function.identity(), LinkedHashMap::new, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(limit)
                .map(Map.Entry::getKey)
                .toList();
    }
}
