package com.yutopia.batch.domain;

import java.util.Arrays;
import java.util.List;

/** 리포트 분류. AI 응답과 규칙 기반 분류가 같은 목록을 사용한다. */
public enum NewsCategory {
    FESTIVAL("축제·행사", "기간이 정해진 축제·공연·전시·카운트다운 같은 행사 개최·프로그램 소식",
            List.of("축제", "페스티벌", "행사", "공연", "전시", "박람회", "festival", "event", "concert")),
    TRANSPORT("교통·출입국", "항공·철도·버스 노선과 요금, 공항, 비자·입출국 제도",
            List.of("항공", "공항", "노선", "철도", "ktx", "비자", "입국", "출국", "면세",
            "flight", "airline", "airport", "visa", "rail")),
    LODGING("숙박·여행업계", "호텔·리조트 등 숙박, 여행사·패키지·예약 플랫폼, 여행업계 실적",
            List.of("호텔", "숙박", "리조트", "여행사", "패키지", "예약", "하나투어", "모두투어",
            "hotel", "resort", "booking")),
    POLICY("관광정책·통계", "정부·지자체·관광공사의 관광 정책·조직·예산, 관광객 통계",
            List.of("관광공사", "문체부", "문화체육관광부", "정책", "지원", "유치", "관광객", "통계", "지자체",
            "policy", "tourists", "visitors", "record")),
    DESTINATION("여행지·명소", "여행지·코스 추천, 명소·자연·체험·맛집 소개",
            List.of("여행지", "명소", "해수욕장", "둘레길", "캠핑", "트레킹", "섬", "야경", "온천", "스키",
            "단풍", "벚꽃", "destination", "beach", "island", "temple")),
    ETC("기타", "위 어디에도 해당하지 않거나 여행과 직접 관련이 없는 기사",
            List.of());

    private final String label;
    private final String description;
    private final List<String> hints;

    NewsCategory(String label, String description, List<String> hints) {
        this.label = label;
        this.description = description;
        this.hints = hints;
    }

    /** AI 프롬프트에 넣는 분류 기준 설명. */
    public String description() {
        return description;
    }

    public String label() {
        return label;
    }

    public List<String> hints() {
        return hints;
    }

    public static List<String> labels() {
        return Arrays.stream(values()).map(NewsCategory::label).toList();
    }

    /** AI 가 목록 밖의 값을 주면 '기타'로 정규화한다. */
    public static String normalizeLabel(String value) {
        if (value == null) {
            return ETC.label;
        }
        String trimmed = value.trim();
        return Arrays.stream(values())
                .filter(c -> c.label.equals(trimmed) || c.name().equalsIgnoreCase(trimmed))
                .map(NewsCategory::label)
                .findFirst()
                .orElse(ETC.label);
    }
}
