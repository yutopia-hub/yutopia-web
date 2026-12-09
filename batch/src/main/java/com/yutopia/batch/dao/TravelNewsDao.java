package com.yutopia.batch.dao;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.yutopia.batch.domain.TravelNews;

@Mapper
public interface TravelNewsDao {

    int countByLinkHash(String linkHash);

    /** 같은 링크가 이미 있으면 무시한다(INSERT IGNORE). 저장되면 1, 중복이면 0. */
    int insertIgnore(TravelNews news);

    /**
     * 요약 대상: 미처리(PENDING) 기사, 그리고 AI 가 켜져 있으면 규칙 기반으로 대체됐던(FALLBACK) 기사 중
     * AI 재시도 횟수가 남은 기사. 최근 기사부터.
     */
    List<TravelNews> findSummaryTargets(@Param("cutoff") LocalDateTime cutoff,
            @Param("aiEnabled") boolean aiEnabled,
            @Param("maxRuns") int maxRuns,
            @Param("limit") int limit);

    int updateSummary(TravelNews news);

    /** 리포트 대상: 기간 내 요약 완료 기사. AI 요약(DONE)과 본문 수집 기사를 우선한다. */
    List<TravelNews> findForReport(@Param("cutoff") LocalDateTime cutoff, @Param("limit") int limit);

    int countCollectedSince(@Param("cutoff") LocalDateTime cutoff);
}
