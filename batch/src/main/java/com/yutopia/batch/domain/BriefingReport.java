package com.yutopia.batch.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

import lombok.Data;

/** briefing_report 테이블. 배치 1회 실행의 결과(건수·헤드라인·PDF 경로·오류)를 저장한다. */
@Data
public class BriefingReport {
    private Long reportId;
    private Long jobExecutionId;
    private String triggerType;
    private LocalDate reportDate;
    private String status;
    private int newsFetched;
    private int newsSaved;
    private int festivalsSaved;
    private int aiDone;
    private int aiFallback;
    private String aiMode;
    private String headline;
    private String pdfPath;
    private String warnings;
    private String errorMessage;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
}
