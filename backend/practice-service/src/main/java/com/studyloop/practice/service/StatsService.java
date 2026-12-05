package com.studyloop.practice.service;

import com.studyloop.practice.vo.CalendarDayVO;
import com.studyloop.practice.vo.DailyStatsVO;
import com.studyloop.practice.vo.StatsOverviewVO;
import com.studyloop.practice.vo.TrendPointVO;
import com.studyloop.practice.vo.WeakChapterVO;

import java.util.List;

/**
 * 统计业务接口。
 */
public interface StatsService {

    StatsOverviewVO overview(Long courseId);

    List<WeakChapterVO> weakChapters(Long courseId);

    List<TrendPointVO> trend(int days, Long courseId);

    List<CalendarDayVO> calendar(String month, Long courseId);

    DailyStatsVO daily(String date, Long courseId);
}
