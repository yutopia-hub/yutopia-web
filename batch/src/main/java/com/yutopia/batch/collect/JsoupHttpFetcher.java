package com.yutopia.batch.collect;

import java.io.IOException;

import org.jsoup.Connection;
import org.jsoup.HttpStatusException;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;

import com.yutopia.batch.config.BriefingProperties;

/** Jsoup Connection 기반 HTTP 조회. 타임아웃·응답 크기 상한을 두고 4xx/5xx 는 예외로 올린다. */
@Component
public class JsoupHttpFetcher implements HttpFetcher {
    private static final int MAX_BODY_BYTES = 5 * 1024 * 1024;

    private final BriefingProperties.Collect settings;

    public JsoupHttpFetcher(BriefingProperties properties) {
        this.settings = properties.collect();
    }

    @Override
    public String fetch(String url) throws IOException {
        try {
            Connection.Response response = Jsoup.connect(url)
                    .userAgent(settings.userAgent())
                    .timeout(settings.timeoutMs())
                    .maxBodySize(MAX_BODY_BYTES)
                    .ignoreContentType(true)
                    .followRedirects(true)
                    .method(Connection.Method.GET)
                    .execute();
            return response.body();
        } catch (HttpStatusException e) {
            throw new IOException("HTTP " + e.getStatusCode() + " 응답: " + safeUrl(url), e);
        }
    }

    /** 오류 메시지에 인증키가 남지 않도록 쿼리스트링을 제거한다. */
    static String safeUrl(String url) {
        int q = url.indexOf('?');
        return q < 0 ? url : url.substring(0, q);
    }
}
