package com.yutopia.batch.collect;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;

import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.domain.ContentLevel;
import com.yutopia.batch.domain.TravelNews;

/**
 * 수집 데이터 가공(F902). 원본을 그대로 저장하지 않고 다음을 수행한다.
 * <ul>
 * <li>HTML 태그·엔티티 제거, 공백 정규화, 길이 제한</li>
 * <li>Google 뉴스 제목의 " - 언론사" 꼬리 제거 및 언론사 분리</li>
 * <li>"(서울=연합뉴스) 홍길동 기자 =" 같은 기사 머리말 제거</li>
 * <li>제목만 반복하는 설명(정보 없음) 제거 → 본문 수준(ContentLevel) 판정</li>
 * <li>기간(lookback) 밖 기사, 여행 키워드가 없는 기사(범용 피드) 제외</li>
 * <li>링크·정규화 제목 해시 생성(중복 제거용)</li>
 * </ul>
 */
@Component
public class NewsCleaner {
    static final int MAX_TITLE = 300;
    static final int MAX_DESCRIPTION = 1000;
    static final int MAX_CONTENT = 3000;

    private static final Pattern SPACES = Pattern.compile("\\s+");
    /** (서울=연합뉴스) 홍길동 기자 = / (세종=뉴스1) 홍길동 기자 = */
    private static final Pattern BYLINE = Pattern.compile("^\\([^()]{1,20}=[^()]{1,20}\\)\\s*([^=]{0,40}=\\s*)?");
    private static final Pattern TRAILING_REPORTER = Pattern.compile("\\s*[가-힣]{2,4}\\s?기자\\s*[a-zA-Z0-9._%+-]*@[a-zA-Z0-9.-]+\\s*$");
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

    private final List<String> keywords;

    public NewsCleaner(BriefingProperties properties) {
        this.keywords = properties.collect().keywords().stream()
                .map(k -> k.toLowerCase(Locale.ROOT))
                .toList();
    }

    public record CleanResult(List<TravelNews> news, int filteredOld, int filteredIrrelevant, int filteredInvalid) {
        public int filtered() {
            return filteredOld + filteredIrrelevant + filteredInvalid;
        }
    }

    public CleanResult clean(BriefingProperties.Source source, List<RawFeedItem> items, LocalDateTime cutoff,
            LocalDateTime now) {
        List<TravelNews> result = new ArrayList<>();
        int old = 0;
        int irrelevant = 0;
        int invalid = 0;
        for (RawFeedItem item : items) {
            String rawPublisher = normalize(htmlToText(item.publisher()));
            String publisher = clip(publisherName(rawPublisher), 100);
            // 제목 꼬리는 원본 표기(" - http://www.x.com/")와 정리된 이름 모두로 제거한다.
            String title = stripPublisherSuffix(
                    stripPublisherSuffix(normalize(htmlToText(item.title())), rawPublisher), publisher);
            String link = item.link() == null ? null : item.link().trim();
            if (title == null || title.length() < 5 || link == null || !link.startsWith("http")) {
                invalid++;
                continue;
            }
            LocalDateTime published = item.publishedAt();
            if (published != null && published.isBefore(cutoff)) {
                old++;
                continue;
            }
            String description = cleanBody(item.description());
            if (description != null
                    && (isTitleEcho(description, title, publisher) || isTitleEcho(description, title, rawPublisher))) {
                description = null;
            }
            Set<String> hits = keywordHits(title + " " + (description == null ? "" : description));
            if (source.requireKeyword() && hits.isEmpty()) {
                irrelevant++;
                continue;
            }

            TravelNews news = new TravelNews();
            news.setSourceCode(source.code());
            news.setSourceName(source.name());
            news.setPublisher(publisher != null ? publisher : source.name());
            news.setLanguage(source.language());
            news.setTitle(clip(title, MAX_TITLE));
            news.setLink(link);
            news.setLinkHash(sha256(link));
            news.setTitleHash(sha256(titleKey(title)));
            news.setDescription(clip(description, MAX_DESCRIPTION));
            news.setContentLevel(description == null ? ContentLevel.TITLE_ONLY : ContentLevel.SNIPPET);
            news.setPublishedAt(published);
            news.setCollectedAt(now);
            news.setKeywordHits(hits.isEmpty() ? null : clip(String.join(",", hits), 300));
            result.add(news);
        }
        result.sort(Comparator.comparing(
                (TravelNews n) -> n.getPublishedAt() == null ? n.getCollectedAt() : n.getPublishedAt()).reversed());
        return new CleanResult(result, old, irrelevant, invalid);
    }

    /** 본문/설명 공통 정제: HTML 제거, 머리말·꼬리 기자 서명 제거, 공백 정규화. */
    public String cleanBody(String raw) {
        String text = normalize(htmlToText(raw));
        if (text == null) {
            return null;
        }
        text = BYLINE.matcher(text).replaceFirst("");
        text = TRAILING_REPORTER.matcher(text).replaceFirst("");
        text = text.trim();
        return text.isEmpty() ? null : text;
    }

    public Set<String> keywordHits(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        Set<String> hits = new LinkedHashSet<>();
        for (String keyword : keywords) {
            if (lower.contains(keyword)) {
                hits.add(keyword);
            }
        }
        return hits;
    }

    static String htmlToText(String raw) {
        if (raw == null) {
            return null;
        }
        return Jsoup.parse(raw).text();
    }

    static String normalize(String text) {
        if (text == null) {
            return null;
        }
        String result = SPACES.matcher(text.replace(' ', ' ')).replaceAll(" ").trim();
        return result.isEmpty() ? null : result;
    }

    /** Google 뉴스 source 가 언론사명 대신 URL 인 경우 도메인만 남긴다. */
    static String publisherName(String publisher) {
        if (publisher == null || !publisher.startsWith("http")) {
            return publisher;
        }
        String host = publisher.replaceFirst("^https?://", "").replaceFirst("^www\\.", "");
        int slash = host.indexOf('/');
        return slash < 0 ? host : host.substring(0, slash);
    }

    static String stripPublisherSuffix(String title, String publisher) {
        if (title == null || publisher == null) {
            return title;
        }
        String suffix = " - " + publisher;
        return title.endsWith(suffix) ? title.substring(0, title.length() - suffix.length()).trim() : title;
    }

    /** Google 뉴스처럼 설명이 "제목 + 언론사"뿐이면 정보가 없는 것으로 본다. */
    static boolean isTitleEcho(String description, String title, String publisher) {
        String d = titleKey(description);
        String t = titleKey(title);
        String p = publisher == null ? "" : titleKey(publisher);
        return d.equals(t) || d.equals(t + p) || (d.startsWith(t) && d.length() - t.length() <= p.length() + 2);
    }

    static String titleKey(String text) {
        return NON_WORD.matcher(text.toLowerCase(Locale.ROOT)).replaceAll("");
    }

    public static String clip(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        return text.substring(0, max - 1).trim() + "…";
    }

    public static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
