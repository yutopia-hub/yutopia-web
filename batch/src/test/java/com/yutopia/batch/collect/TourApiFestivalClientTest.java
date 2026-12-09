package com.yutopia.batch.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.support.FixtureHttpFetcher;
import com.yutopia.batch.support.TestProperties;

class TourApiFestivalClientTest {
    private final BriefingProperties properties = TestProperties.create();
    private final FixtureHttpFetcher http = new FixtureHttpFetcher();
    private final TourApiFestivalClient client = new TourApiFestivalClient(http, new NewsCleaner(properties), properties);

    @Test
    void 행사정보를_요청하고_파싱한다() throws IOException {
        LocalDate today = LocalDate.of(2026, 12, 9);

        List<Festival> festivals = client.fetchFrom(today, LocalDateTime.now());

        assertThat(http.requested.get(0))
                .startsWith("https://apis.example.com/KorService2/searchFestival2?serviceKey=a%2Bb%3D%3D&")
                .contains("eventStartDate=20261209", "MobileOS=ETC", "numOfRows=50");
        assertThat(festivals).hasSize(4);
        Festival first = festivals.get(0);
        assertThat(first.getContentId()).isEqualTo("900001");
        assertThat(first.getAddress()).isEqualTo("강원특별자치도 평창군 대관령면");
        assertThat(first.getLat()).isEqualTo(37.6);
        assertThat(first.getLng()).isEqualTo(128.6);
    }

    @Test
    void 인증키_오류와_결과코드_오류를_예외로_알린다() {
        String gateway = "<OpenAPI_ServiceResponse><cmmMsgHeader><returnAuthMsg>SERVICE_KEY_IS_NOT_REGISTERED_ERROR"
                + "</returnAuthMsg></cmmMsgHeader></OpenAPI_ServiceResponse>";
        assertThatThrownBy(() -> client.parse(gateway, LocalDateTime.now()))
                .hasMessageContaining("SERVICE_KEY_IS_NOT_REGISTERED_ERROR");

        String error = "<response><header><resultCode>10</resultCode><resultMsg>INVALID_REQUEST_PARAMETER_ERROR"
                + "</resultMsg></header></response>";
        assertThatThrownBy(() -> client.parse(error, LocalDateTime.now()))
                .hasMessageContaining("INVALID_REQUEST_PARAMETER_ERROR");

        assertThatThrownBy(() -> client.parse("<html>점검 중</html>", LocalDateTime.now()))
                .hasMessageContaining("인식할 수 없습니다");
    }

    @Test
    void 인코딩된_키와_디코딩된_키를_같게_처리한다() {
        assertThat(TourApiFestivalClient.encodeKey("a+b==")).isEqualTo("a%2Bb%3D%3D");
        assertThat(TourApiFestivalClient.encodeKey("a%2Bb%3D%3D")).isEqualTo("a%2Bb%3D%3D");
    }

    @Test
    void 오류_메시지에서_쿼리스트링의_키를_숨긴다() {
        assertThat(JsoupHttpFetcher.safeUrl("https://x.example/api?serviceKey=SECRET&a=1")).isEqualTo("https://x.example/api");
    }
}
