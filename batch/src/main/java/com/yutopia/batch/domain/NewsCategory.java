package com.yutopia.batch.domain;

import java.util.Arrays;
import java.util.List;

/** 리포트 분류. AI 응답과 규칙 기반 분류가 같은 목록을 사용한다. */
public enum NewsCategory {
    FESTIVAL("축제·행사", List.of("축제", "페스티벌", "행사", "공연", "전시", "박람회", "festival", "event", "concert")),
    TRANSPORT("교통·출입국", List.of("항공", "공항", "노선", "철도", "ktx", "비자", "입국", "출국", "면세",
            "flight", "airline", "airport", "visa", "rail")),
    LODGING("숙박·여행업계", List.of("호텔", "숙박", "리조트", "여행사", "패키지", "예약", "하나투어", "모두투어",
            "hotel", "resort", "booking")),
    POLICY("관광정책·통계", List.of("관광공사", "문체부", "문화체육관광부", "정책", "지원", "유치", "관광객", "통계", "지자체",
            "policy", "tourists", "visitors", "record")),
    DESTINATION("여행지·명소", List.of("여행지", "명소", "해수욕장", "둘레길", "캠핑", "트레킹", "섬", "야경", "온천", "스키",
            "단풍", "벚꽃", "destination", "beach", "island", "temple")),
    ETC("기타", List.of());

    private final String label;
    private final List<String> hints;

    NewsCategory(String label, List<String> hints) {
        this.label = label;
        this.hints = hints;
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
