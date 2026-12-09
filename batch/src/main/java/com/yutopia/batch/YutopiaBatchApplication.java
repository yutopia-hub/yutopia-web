package com.yutopia.batch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 윷토피아 여행 데일리 브리핑 배치.
 * 여행 뉴스 RSS · TourAPI 축제 정보를 수집 → DB 저장 → AI 요약/번역 → PDF 리포트까지 자동화한다.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class YutopiaBatchApplication {
    public static void main(String[] args) {
        SpringApplication.run(YutopiaBatchApplication.class, args);
    }
}
