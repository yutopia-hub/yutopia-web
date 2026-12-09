package com.yutopia.batch.collect;

import java.io.IOException;
import java.util.Optional;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

/**
 * 기사 페이지를 Jsoup 으로 열어 본문을 추출한다(데이터 보강).
 * RSS 설명이 짧으면 AI 요약이 제목 재진술에 그치기 때문에, 본문 수집이 가능한 소스에만 적용한다.
 */
@Component
public class ArticleBodyExtractor {
    private final HttpFetcher fetcher;
    private final NewsCleaner cleaner;

    public ArticleBodyExtractor(HttpFetcher fetcher, NewsCleaner cleaner) {
        this.fetcher = fetcher;
        this.cleaner = cleaner;
    }

    public Optional<String> extract(String url, String selector) throws IOException {
        Document doc = Jsoup.parse(fetcher.fetch(url), url);
        doc.select("script, style, noscript, figure, iframe").remove();
        String body = String.join(" ", doc.select(selector).eachText());
        String cleaned = cleaner.cleanBody(body);
        if (cleaned == null || cleaned.length() < 40) {
            Element og = doc.selectFirst("meta[property=og:description]");
            cleaned = og == null ? null : cleaner.cleanBody(og.attr("content"));
        }
        return Optional.ofNullable(NewsCleaner.clip(cleaned, NewsCleaner.MAX_CONTENT));
    }
}
