package com.studyloop.practice.service;

import com.studyloop.practice.vo.DayDetailVO;
import com.studyloop.practice.vo.StatsOverviewVO;
import com.studyloop.practice.vo.TrendPointVO;
import com.studyloop.practice.vo.WeakChapterVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 统计业务接口。
 */
public interface StatsService {

    StatsOverviewVO overview();

    List<WeakChapterVO> weakChapters();

    List<TrendPointVO> trend(int days);

    /** 日历：按天汇总某个区间内的作答 */
    List<TrendPointVO> calendar(LocalDate from, LocalDate to);

    /** 某一天的作答明细，包含当天做错的题 */
    DayDetailVO dayDetail(LocalDate date);
}
