package com.yutopia.batch.support;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.yutopia.batch.collect.HttpFetcher;

/** URL 일부로 fixture 를 골라 돌려주는 가짜 HTTP. 날짜 placeholder 는 실행 시각 기준으로 치환한다. */
public class FixtureHttpFetcher implements HttpFetcher {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final Map<String, String> routes = Map.of(
            "%EA%B5%AD%EB%82%B4", "google-ko.xml",      // 국내여행
            "%EC%A7%80%EC%97%AD", "google-ko.xml",      // 지역축제 (같은 기사 → 링크 중복 제거 검증)
            "hl=en-US", "google-en.xml",
            "yna.co.kr/rss", "yonhap.xml",
            "yna.co.kr/view/TEST0001", "yonhap-article.html",
            "searchFestival2", "festival.xml");

    public final List<String> requested = new CopyOnWriteArrayList<>();
    public volatile boolean failAll;
    public volatile boolean failFestival;

    @Override
    public String fetch(String url) throws IOException {
        requested.add(url);
        if (failAll || (failFestival && url.contains("searchFestival2"))) {
            throw new IOException("테스트용 네트워크 실패");
        }
        return routes.entrySet().stream()
                .filter(e -> url.contains(e.getKey()))
                .findFirst()
                .map(e -> load(e.getValue()))
                .orElseThrow(() -> new IOException("HTTP 404 응답: " + url));
    }

    public void reset() {
        requested.clear();
        failAll = false;
        failFestival = false;
    }

    public static String load(String name) {
        try (InputStream in = FixtureHttpFetcher.class.getResourceAsStream("/fixtures/" + name)) {
            if (in == null) {
                throw new IllegalArgumentException("fixture 없음: " + name);
            }
            return fill(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static String fill(String text) {
        ZonedDateTime now = ZonedDateTime.now(SEOUL).minusHours(1);
        LocalDate today = LocalDate.now(SEOUL);
        DateTimeFormatter basic = DateTimeFormatter.BASIC_ISO_DATE;
        return text
                .replace("{{NOW_RFC}}", now.format(DateTimeFormatter.RFC_1123_DATE_TIME))
                .replace("{{NOW_GMT}}", now.withZoneSameInstant(ZoneId.of("GMT")).format(DateTimeFormatter.RFC_1123_DATE_TIME))
                .replace("{{OLD_RFC}}", now.minusYears(3).format(DateTimeFormatter.RFC_1123_DATE_TIME))
                .replace("{{YESTERDAY}}", today.minusDays(1).format(basic))
                .replace("{{MINUS30}}", today.minusDays(30).format(basic))
                .replace("{{MINUS5}}", today.minusDays(5).format(basic))
                .replace("{{PLUS3}}", today.plusDays(3).format(basic))
                .replace("{{PLUS30}}", today.plusDays(30).format(basic));
    }
}
