package com.studyloop.practice.service.impl;

import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.common.result.Result;
import com.studyloop.practice.client.InsightClient;
import com.studyloop.practice.mapper.StatsMapper;
import com.studyloop.practice.mapper.projection.DailyQuestionRow;
import com.studyloop.practice.service.StatsService;
import com.studyloop.practice.util.JsonConverter;
import com.studyloop.practice.util.StreakCalculator;
import com.studyloop.practice.vo.CalendarDayVO;
import com.studyloop.practice.vo.DailyQuestionVO;
import com.studyloop.practice.vo.DailyStatsVO;
import com.studyloop.practice.vo.StatsOverviewVO;
import com.studyloop.practice.vo.TrendPointVO;
import com.studyloop.practice.vo.WeakChapterVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 统计业务实现。
 * <p>
 * 作答数据在本库里直接聚合；"今天到期"和"已掌握"由 insight 服务提供，
 * 因为排期和掌握度都在那边。insight 挂了就退化成 0，不影响其他数字。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class StatsServiceImpl implements StatsService {

    private static final Logger LOG = LoggerFactory.getLogger(StatsServiceImpl.class);

    private final StatsMapper statsMapper;
    private final InsightClient insightClient;

    public StatsServiceImpl(StatsMapper statsMapper, InsightClient insightClient) {
        this.statsMapper = statsMapper;
        this.insightClient = insightClient;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public StatsOverviewVO overview(Long courseId) {
        Long userId = UserContext.requireUserId();

        StatsOverviewVO vo = new StatsOverviewVO();
        vo.setTotalQuestions(statsMapper.countQuestions(userId, courseId));
        vo.setReviewedToday(statsMapper.countReviewedToday(userId, courseId));
        vo.setTotalReviews(statsMapper.countAllReviews(userId, courseId));
        vo.setStreakDays(StreakCalculator.calculate(
                statsMapper.recentReviewDates(userId, courseId), LocalDate.now()));

        try {
            Result<Map<String, Object>> summary = insightClient.summary(userId, courseId);
            if (summary != null && summary.getData() != null) {
                vo.setDueToday(asLong(summary.getData().get("dueToday")));
                vo.setMasteredQuestions(asLong(summary.getData().get("mastered")));
            }
        } catch (Exception e) {
            LOG.warn("取掌握度汇总失败，看板退化为 0: {}", e.getMessage());
        }
        return vo;
    }

    private long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<WeakChapterVO> weakChapters(Long courseId) {
        Long userId = UserContext.requireUserId();

        List<WeakChapterVO> list = statsMapper.weakChapters(userId, courseId);
        for (WeakChapterVO item : list) {
            if (item.getTotalCount() > 0) {
                item.setWrongRate((double) item.getWrongCount() / item.getTotalCount());
            }
        }
        return list;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<TrendPointVO> trend(int days, Long courseId) {
        Long userId = UserContext.requireUserId();

        int range = days <= 0 ? 30 : Math.min(days, 180);
        LocalDate fromDate = LocalDate.now().minusDays(range);

        List<TrendPointVO> list = statsMapper.trend(userId, fromDate, courseId);
        for (TrendPointVO item : list) {
            if (item.getReviewCount() > 0) {
                item.setAccuracy((double) item.getCorrectCount() / item.getReviewCount());
            }
        }
        return list;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<CalendarDayVO> calendar(String month, Long courseId) {
        Long userId = UserContext.requireUserId();
        YearMonth yearMonth;
        try {
            yearMonth = YearMonth.parse(month);
        } catch (DateTimeParseException | NullPointerException e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "month 格式应为 yyyy-MM");
        }
        LocalDateTime from = yearMonth.atDay(1).atStartOfDay();
        LocalDateTime to = yearMonth.plusMonths(1).atDay(1).atStartOfDay();
        return statsMapper.calendar(userId, from, to, courseId);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public DailyStatsVO daily(String date, Long courseId) {
        Long userId = UserContext.requireUserId();
        LocalDate day;
        try {
            day = LocalDate.parse(date);
        } catch (DateTimeParseException | NullPointerException e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "date 格式应为 yyyy-MM-dd");
        }
        DailyStatsVO summary = statsMapper.dailySummary(userId, day, courseId);
        if (summary == null) {
            summary = new DailyStatsVO();
            summary.setDate(day);
        }
        List<DailyQuestionVO> questions = new ArrayList<>();
        for (DailyQuestionRow row : statsMapper.dailyQuestions(userId, day, courseId)) {
            DailyQuestionVO item = new DailyQuestionVO();
            item.setAttemptId(row.getAttemptId());
            item.setQuestionId(row.getQuestionId());
            item.setStem(row.getStem());
            item.setType(row.getType());
            item.setOptions(JsonConverter.toList(row.getOptions()));
            item.setAnswer(JsonConverter.toList(row.getAnswer()));
            item.setAnalysis(row.getAnalysis());
            item.setScore(row.getScore());
            item.setCorrect(row.getScore() != null && row.getScore() >= 1);
            item.setCostMs(row.getCostMs());
            item.setAnsweredAt(row.getAnsweredAt());
            questions.add(item);
        }
        summary.setQuestions(questions);
        summary.setAccuracy(summary.getReviewCount() == 0
                ? 0.0 : (double) summary.getCorrectCount() / summary.getReviewCount());
        return summary;
    }
}
