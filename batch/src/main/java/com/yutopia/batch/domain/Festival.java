package com.yutopia.batch.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

import lombok.Data;

/** briefing_festival 테이블. TourAPI(searchFestival2) 행사 정보를 정제해 저장한다. */
@Data
public class Festival {
    private Long festivalId;
    private String contentId;
    private String title;
    private String address;
    private String areaCode;
    private LocalDate startDate;
    private LocalDate endDate;
    private String imageUrl;
    private String tel;
    private Double lat;
    private Double lng;
    private LocalDateTime collectedAt;

    public boolean isOngoing(LocalDate today) {
        return startDate != null && endDate != null && !startDate.isAfter(today) && !endDate.isBefore(today);
    }
}
