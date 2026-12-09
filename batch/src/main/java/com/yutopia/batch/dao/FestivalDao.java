package com.yutopia.batch.dao;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.yutopia.batch.domain.Festival;

@Mapper
public interface FestivalDao {

    /** content_id 기준 upsert. 일정·주소가 바뀌면 갱신한다. */
    int upsert(Festival festival);

    /** [from, until] 기간과 겹치는 축제(진행 중 포함)를 시작일 순으로. */
    List<Festival> findOverlapping(@Param("from") LocalDate from, @Param("until") LocalDate until,
            @Param("limit") int limit);
}
