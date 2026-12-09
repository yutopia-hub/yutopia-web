package com.yutopia.batch.dao;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.yutopia.batch.domain.BriefingReport;

@Mapper
public interface BriefingReportDao {

    int insert(BriefingReport report);

    int update(BriefingReport report);

    BriefingReport findById(Long reportId);

    List<BriefingReport> findRecent(int limit);
}
