package com.yutopia.batch.pdf;

import java.time.LocalDateTime;
import java.util.List;

import com.yutopia.batch.domain.Festival;
import com.yutopia.batch.domain.TravelNews;

/** PDF 한 부를 만드는 데 필요한 모든 값. 앞 Step 들이 ExecutionContext 로 넘긴 값과 DB 조회 결과를 합친다. */
public record BriefingReportModel(
        LocalDateTime generatedAt,
        Long jobExecutionId,
        int lookbackHours,
        String headline,
        String aiMode,
        int newsFetched,
        int newsSaved,
        int aiDone,
        int aiFallback,
        List<TravelNews> news,
        List<Festival> festivals,
        List<String> sourceNames,
        List<String> warnings) {
}
