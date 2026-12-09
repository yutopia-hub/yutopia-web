package com.yutopia.batch.pdf;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.yutopia.batch.ai.RuleBasedSummarizer;
import com.yutopia.batch.domain.ContentLevel;
import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.domain.NewsCategory;
import com.yutopia.batch.domain.SummaryStatus;
import com.yutopia.batch.domain.TravelNews;

/**
 * 리포트 HTML 생성. 템플릿(templates/briefing-report.html)을 Jsoup 으로 읽어 각 영역을 DOM 으로 채운다.
 * 문자열 이어붙이기 대신 DOM API 를 쓰므로 수집 데이터의 특수문자/태그가 자동으로 이스케이프된다.
 */
@Component
public class BriefingHtmlRenderer {
    private static final String TEMPLATE = "templates/briefing-report.html";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");
    private static final DateTimeFormatter DATETIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("MM/dd HH:mm");
    private static final DateTimeFormatter MD = DateTimeFormatter.ofPattern("M/d");

    private final String template;

    public BriefingHtmlRenderer() {
        try (InputStream in = new ClassPathResource(TEMPLATE).getInputStream()) {
            this.template = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("리포트 템플릿을 읽을 수 없습니다: " + TEMPLATE, e);
        }
    }

    public Document render(BriefingReportModel m) {
        Document doc = Jsoup.parse(template);
        doc.outputSettings().prettyPrint(false);
        LocalDate today = m.generatedAt().toLocalDate();

        byId(doc, "report-date").text(today.format(DATE));
        byId(doc, "report-weekday").text(today.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.KOREAN));
        boolean festivalSource = m.sourceNames().stream().anyMatch(s -> s.contains("TourAPI"));
        byId(doc, "subtitle").text("최근 " + m.lookbackHours() + "시간 여행 뉴스"
                + (festivalSource ? " · TourAPI 축제 정보" : "") + " · 생성 "
                + m.generatedAt().format(DATETIME) + " · 실행 #" + m.jobExecutionId());

        Element stats = byId(doc, "stats");
        stat(stats, "수집한 기사", m.newsFetched(), "RSS 원본 항목");
        stat(stats, "신규 저장", m.newsSaved(), "정제·중복 제거 후");
        stat(stats, "AI 요약", m.aiDone(), "규칙 기반 대체 " + m.aiFallback() + "건");
        stat(stats, "축제", m.festivals().size(), "진행 중·다가오는 일정");

        byId(doc, "headline").text(safe(m.headline()));
        byId(doc, "ai-mode").text("요약 엔진: " + safe(m.aiMode()));

        renderCategories(byId(doc, "category-bars"), m.news());
        renderKeywords(byId(doc, "keywords"), m.news());
        renderQuality(byId(doc, "quality-bars"), m.news());
        renderNews(byId(doc, "news-list"), m.news());
        renderFestivals(byId(doc, "festivals"), m.festivals(), today);
        renderNotice(byId(doc, "notice"), m);
        return doc;
    }

    private static void stat(Element row, String label, int value, String note) {
        Element box = row.appendElement("td").appendElement("div").addClass("stat");
        box.appendElement("div").addClass("stat-label").text(label);
        box.appendElement("div").addClass("stat-value").text(String.valueOf(value));
        box.appendElement("div").addClass("stat-note").text(note);
    }

    private static void renderCategories(Element table, List<TravelNews> news) {
        Map<String, Long> counts = news.stream().collect(Collectors.groupingBy(
                n -> n.getCategory() == null ? NewsCategory.ETC.label() : n.getCategory(), Collectors.counting()));
        Map<String, Long> ordered = new LinkedHashMap<>();
        Arrays.stream(NewsCategory.values()).map(NewsCategory::label)
                .filter(counts::containsKey).forEach(l -> ordered.put(l, counts.get(l)));
        if (ordered.isEmpty()) {
            table.appendElement("tr").appendElement("td").addClass("empty").text("요약된 기사가 없습니다.");
            return;
        }
        long max = ordered.values().stream().mapToLong(Long::longValue).max().orElse(1);
        ordered.forEach((label, count) -> bar(table, label, count, max, ""));
    }

    private static void renderQuality(Element table, List<TravelNews> news) {
        if (news.isEmpty()) {
            table.appendElement("tr").appendElement("td").addClass("empty").text("데이터 없음");
            return;
        }
        long total = news.size();
        for (ContentLevel level : ContentLevel.values()) {
            long count = news.stream().filter(n -> n.getContentLevel() == level).count();
            bar(table, "입력: " + level.label(), count, total, level == ContentLevel.TITLE_ONLY ? "muted" : "");
        }
        long ai = news.stream().filter(n -> n.getSummaryStatus() == SummaryStatus.DONE).count();
        bar(table, "AI 요약", ai, total, "accent");
        bar(table, "규칙 기반", total - ai, total, "muted");
    }

    private static void bar(Element table, String label, long count, long max, String fillClass) {
        Element tr = table.appendElement("tr");
        tr.appendElement("td").addClass("label").text(label);
        int pct = max == 0 ? 0 : (int) Math.max(count == 0 ? 0 : 4, Math.round(count * 100.0 / max));
        Element track = tr.appendElement("td").appendElement("div").addClass("track");
        if (pct > 0) {
            Element fill = track.appendElement("div").addClass("fill").attr("style", "width: " + pct + "%;");
            if (!fillClass.isEmpty()) {
                fill.addClass(fillClass);
            }
        }
        tr.appendElement("td").addClass("count").text(String.valueOf(count));
    }

    private static void renderKeywords(Element box, List<TravelNews> news) {
        List<String> keywords = RuleBasedSummarizer.topKeywords(news, 12);
        if (keywords.isEmpty()) {
            box.appendElement("div").addClass("empty").text("키워드 없음");
            return;
        }
        keywords.forEach(k -> box.appendElement("span").addClass("chip").text("#" + safe(k)));
    }

    private static void renderNews(Element list, List<TravelNews> news) {
        if (news.isEmpty()) {
            list.appendElement("div").addClass("empty").text("이번 기간에 요약된 여행 뉴스가 없습니다.");
            return;
        }
        int i = 0;
        for (TravelNews n : news) {
            i++;
            Element row = list.appendElement("div").addClass("news").appendElement("table").appendElement("tr");
            row.appendElement("td").addClass("num").text(String.format("%02d", i));
            Element body = row.appendElement("td");
            Element head = body.appendElement("div");
            Element cat = head.appendElement("span").addClass("cat").text(safe(n.getCategory()));
            if (n.getSummaryStatus() != SummaryStatus.DONE) {
                cat.addClass("fallback");
            }
            head.appendElement("span").addClass("title").text(safe(n.displayTitle()));
            if (n.isForeign() && n.getTitleKo() != null && !n.getTitleKo().equals(n.getTitle())) {
                body.appendElement("div").addClass("orig").text("원제: " + safe(n.getTitle()));
            } else if (!n.isForeign() && n.getTitleEn() != null) {
                body.appendElement("div").addClass("orig").text("EN: " + safe(n.getTitleEn()));
            }
            body.appendElement("p").addClass("summary").text(safe(n.getSummaryKo()));
            Element meta = body.appendElement("div").addClass("meta");
            meta.appendText(String.join(" · ",
                    safe(n.getPublisher()),
                    n.getPublishedAt() == null ? "시각 미상" : n.getPublishedAt().format(SHORT),
                    "입력 " + n.getContentLevel().label(),
                    n.getSummaryStatus() == SummaryStatus.DONE ? "AI 요약" : "규칙 기반 요약") + " · ");
            meta.appendElement("a").attr("href", n.getLink()).text("원문 보기");
        }
    }

    private static void renderFestivals(Element box, List<Festival> festivals, LocalDate today) {
        if (festivals.isEmpty()) {
            box.appendElement("div").addClass("empty")
                    .text("표시할 축제 정보가 없습니다. (TourAPI 인증키 TOUR_API_SERVICE_KEY 설정 시 수집)");
            return;
        }
        Element table = box.appendElement("table").addClass("fest");
        Element head = table.appendElement("tr");
        for (String h : List.of("상태", "기간", "축제명", "장소")) {
            head.appendElement("th").text(h);
        }
        for (Festival f : festivals) {
            Element tr = table.appendElement("tr");
            if (f.isOngoing(today)) {
                tr.appendElement("td").appendElement("span").addClass("badge-on").text("진행 중");
            } else {
                long days = ChronoUnit.DAYS.between(today, f.getStartDate());
                tr.appendElement("td").appendElement("span").addClass("badge-soon").text("D-" + days);
            }
            tr.appendElement("td").text(f.getStartDate().format(MD) + " ~ " + f.getEndDate().format(MD));
            tr.appendElement("td").text(safe(f.getTitle()));
            tr.appendElement("td").text(safe(f.getAddress() == null ? "-" : f.getAddress()));
        }
    }

    private static void renderNotice(Element box, BriefingReportModel m) {
        box.appendElement("div").text("데이터 출처: " + String.join(", ", m.sourceNames())
                + ". 수집·정제·요약·문서화는 Spring Batch 가 자동 수행했습니다.");
        box.appendElement("div").text("AI 요약은 원문을 대체하지 않습니다. 정확한 일정·내용은 '원문 보기'로 확인하세요. "
                + "회색 분류 표시는 AI 대신 규칙 기반(앞 문장 추출)으로 요약된 기사입니다.");
        for (String warning : m.warnings()) {
            box.appendElement("div").addClass("warn").text("[주의] " + safe(warning));
        }
    }

    private static Element byId(Document doc, String id) {
        Element el = doc.getElementById(id);
        if (el == null) {
            throw new IllegalStateException("템플릿에 #" + id + " 요소가 없습니다.");
        }
        return el;
    }

    /** 내장 한글 폰트(나눔고딕)에 없는 이모지 등 보조 평면 문자를 제거한다. */
    static String safe(String text) {
        if (text == null) {
            return "";
        }
        return text.codePoints().filter(cp -> cp < 0x10000 && !Character.isISOControl(cp))
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
    }
}
