package com.yutopia.batch.support;

import java.time.ZoneId;
import java.util.List;

import com.yutopia.batch.config.BriefingProperties;
import com.yutopia.batch.config.BriefingProperties.StartupRun;

/** 스프링 없이 단위 테스트할 때 쓰는 설정 값. */
public final class TestProperties {
    private TestProperties() {
    }

    public static final List<String> KEYWORDS = List.of("여행", "관광", "축제", "호텔", "숙박", "travel", "festival");

    public static BriefingProperties create() {
        return create(new BriefingProperties.Ai(10, 2, 3, 0, 3));
    }

    public static BriefingProperties create(BriefingProperties.Ai ai) {
        return new BriefingProperties(
                ZoneId.of("Asia/Seoul"),
                StartupRun.NONE,
                List.of(source(false)),
                new BriefingProperties.Collect(48, 20, 5, 0, 1000, "test-agent", KEYWORDS, "target/test-output/dataset"),
                ai,
                new BriefingProperties.Festival(true, "https://apis.example.com/KorService2", "a%2Bb==", 14, 50, 10),
                new BriefingProperties.Report("target/test-output/reports", 12, false));
    }

    public static BriefingProperties.Source source(boolean requireKeyword) {
        return new BriefingProperties.Source("test", "테스트 피드", "https://feed.example.com/rss", "ko",
                requireKeyword, null, true);
    }
}
