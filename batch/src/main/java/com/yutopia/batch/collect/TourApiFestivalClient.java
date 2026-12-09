package com.yutopia.batch.collect;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.stereotype.Component;

import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.domain.Festival;

/** 한국관광공사 TourAPI(KorService2) 행사정보조회(searchFestival2). XML 응답을 Jsoup 으로 파싱한다. */
@Component
public class TourApiFestivalClient {
    private static final DateTimeFormatter BASIC = DateTimeFormatter.BASIC_ISO_DATE;

    private final HttpFetcher fetcher;
    private final NewsCleaner cleaner;
    private final BriefingProperties.Festival settings;

    public TourApiFestivalClient(HttpFetcher fetcher, NewsCleaner cleaner, BriefingProperties properties) {
        this.fetcher = fetcher;
        this.cleaner = cleaner;
        this.settings = properties.festival();
    }

    public List<Festival> fetchFrom(LocalDate startDate, LocalDateTime collectedAt) throws IOException {
        String url = settings.baseUrl() + "/searchFestival2"
                + "?serviceKey=" + encodeKey(settings.serviceKey())
                + "&MobileOS=ETC&MobileApp=YutopiaBatch&arrange=A&pageNo=1"
                + "&numOfRows=" + settings.fetchSize()
                + "&eventStartDate=" + startDate.format(BASIC);
        return parse(fetcher.fetch(url), collectedAt);
    }

    List<Festival> parse(String xml, LocalDateTime collectedAt) throws IOException {
        Document doc = Jsoup.parse(xml, "", Parser.xmlParser());
        // 공공데이터포털 게이트웨이 오류(인증키 미등록, 트래픽 초과 등)
        Element gatewayError = doc.selectFirst("returnAuthMsg");
        if (gatewayError != null) {
            throw new IOException("TourAPI 게이트웨이 오류: " + gatewayError.text());
        }
        Element resultCode = doc.selectFirst("header > resultCode");
        if (resultCode != null && !"0000".equals(resultCode.text().trim())) {
            Element msg = doc.selectFirst("header > resultMsg");
            throw new IOException("TourAPI 오류 " + resultCode.text() + ": " + (msg == null ? "" : msg.text()));
        }
        if (resultCode == null && doc.selectFirst("items") == null) {
            throw new IOException("TourAPI 응답 형식을 인식할 수 없습니다.");
        }

        List<Festival> festivals = new ArrayList<>();
        for (Element item : doc.select("items > item")) {
            String contentId = text(item, "contentid");
            String title = cleaner.cleanBody(text(item, "title"));
            LocalDate start = date(text(item, "eventstartdate"));
            LocalDate end = date(text(item, "eventenddate"));
            if (contentId == null || title == null || start == null) {
                continue;
            }
            Festival festival = new Festival();
            festival.setContentId(contentId);
            festival.setTitle(NewsCleaner.clip(title, 300));
            String address = join(text(item, "addr1"), text(item, "addr2"));
            festival.setAddress(NewsCleaner.clip(address, 300));
            festival.setAreaCode(text(item, "areacode"));
            festival.setStartDate(start);
            festival.setEndDate(end == null || end.isBefore(start) ? start : end);
            festival.setImageUrl(NewsCleaner.clip(text(item, "firstimage"), 500));
            festival.setTel(NewsCleaner.clip(cleaner.cleanBody(text(item, "tel")), 100));
            festival.setLat(number(text(item, "mapy")));
            festival.setLng(number(text(item, "mapx")));
            festival.setCollectedAt(collectedAt);
            festivals.add(festival);
        }
        return festivals;
    }

    /**
     * 공공데이터포털 키는 인코딩(%2B…)/디코딩(+, /, =) 두 형태로 발급된다.
     * 디코딩 키의 '+'를 URLDecoder 가 공백으로 바꾸지 않도록 '%'가 있을 때만 디코딩한 뒤 다시 인코딩한다.
     */
    static String encodeKey(String key) {
        String trimmed = key.trim();
        String decoded = trimmed.contains("%") ? URLDecoder.decode(trimmed, StandardCharsets.UTF_8) : trimmed;
        return URLEncoder.encode(decoded, StandardCharsets.UTF_8);
    }

    private static String text(Element item, String tag) {
        Element child = item.selectFirst(tag);
        if (child == null) {
            return null;
        }
        String value = child.text().trim();
        return value.isEmpty() ? null : value;
    }

    private static String join(String a, String b) {
        if (a == null) {
            return b;
        }
        return b == null ? a : a + " " + b;
    }

    private static LocalDate date(String value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value, BASIC);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static Double number(String value) {
        if (value == null) {
            return null;
        }
        try {
            double parsed = Double.parseDouble(value);
            return parsed == 0 ? null : parsed;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
