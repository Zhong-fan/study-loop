package com.studyloop.practice.mapper;

import com.studyloop.practice.vo.CalendarDayVO;
import com.studyloop.practice.vo.DailyStatsVO;
import com.studyloop.practice.mapper.projection.DailyQuestionRow;
import com.studyloop.practice.vo.TrendPointVO;
import com.studyloop.practice.vo.WeakChapterVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 统计用的查询。
 * <p>
 * 数据源统一是 attempt（作答流水）和 question：
 * 复习卡和复习流水已经移除，排期相关的东西在 insight 服务里。
 * <p>
 * courseId 为 null 表示全部课程；SQL 里用
 * {@code (#{courseId} IS NULL OR q.course_id = #{courseId})} 保留一个方法。
 */
// [注解] @Mapper：MyBatis-Plus Mapper 接口：由 MyBatis 生成代理，是当前服务访问自己数据库的持久层边界；Service 通过它读写本服务表，服务之间不能互相访问数据库。
@Mapper
public interface StatsMapper {

    // [注解] @Select：MyBatis 注解式 SQL：把查询绑定到 Mapper 方法；SQL 只访问当前服务自己的表，复杂 SQL 显式写出便于数据所有权和性能审计。
    @Select("SELECT COUNT(*) FROM question q WHERE q.user_id = #{userId} AND q.deleted = 0 "
            + "AND q.review_status = 'ACCEPTED' AND (#{courseId} IS NULL OR q.course_id = #{courseId})")
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    long countQuestions(@Param("userId") Long userId, @Param("courseId") Long courseId);

    // [注解] @Select：MyBatis 注解式 SQL：把查询绑定到 Mapper 方法；SQL 只访问当前服务自己的表，复杂 SQL 显式写出便于数据所有权和性能审计。
    @Select("SELECT COUNT(*) FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId}) AND a.answered_at >= CURDATE()")
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    long countReviewedToday(@Param("userId") Long userId, @Param("courseId") Long courseId);

    // [注解] @Select：MyBatis 注解式 SQL：把查询绑定到 Mapper 方法；SQL 只访问当前服务自己的表，复杂 SQL 显式写出便于数据所有权和性能审计。
    @Select("SELECT COUNT(*) FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId})")
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    long countAllReviews(@Param("userId") Long userId, @Param("courseId") Long courseId);

    /** 最近作答过的日期，倒序，最多取 400 天够用了 */
    // [注解] @Select：MyBatis 注解式 SQL：把查询绑定到 Mapper 方法；SQL 只访问当前服务自己的表，复杂 SQL 显式写出便于数据所有权和性能审计。
    @Select("SELECT DISTINCT DATE(a.answered_at) AS d FROM attempt a "
            + "JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId}) "
            + "ORDER BY d DESC LIMIT 400")
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    List<LocalDate> recentReviewDates(@Param("userId") Long userId, @Param("courseId") Long courseId);

    /**
     * 薄弱章节：得分低于 1 的次数占该章总作答次数的比例。
     * question 和 attempt 都在 study_review 里，可以放心 JOIN。
     */
    // [注解] @Select：MyBatis 注解式 SQL：把查询绑定到 Mapper 方法；SQL 只访问当前服务自己的表，复杂 SQL 显式写出便于数据所有权和性能审计。
    @Select("SELECT q.chapter_id AS chapterId, "
            + "       SUM(CASE WHEN a.score < 1 THEN 1 ELSE 0 END) AS wrongCount, "
            + "       COUNT(*) AS totalCount "
            + "FROM attempt a "
            + "JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.chapter_id IS NOT NULL AND q.deleted = 0 "
            + "AND q.review_status = 'ACCEPTED' AND (#{courseId} IS NULL OR q.course_id = #{courseId}) "
            + "GROUP BY q.chapter_id "
            + "ORDER BY wrongCount / NULLIF(totalCount, 0) DESC, wrongCount DESC "
            + "LIMIT 5")
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    List<WeakChapterVO> weakChapters(@Param("userId") Long userId, @Param("courseId") Long courseId);

    /** 按天汇总作答量，fromDate 由 Java 算好再传进来 */
    // [注解] @Select：MyBatis 注解式 SQL：把查询绑定到 Mapper 方法；SQL 只访问当前服务自己的表，复杂 SQL 显式写出便于数据所有权和性能审计。
    @Select("SELECT DATE(a.answered_at) AS statDate, "
            + "       COUNT(*) AS reviewCount, "
            + "       SUM(CASE WHEN a.score >= 1 THEN 1 ELSE 0 END) AS correctCount "
            + "FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId}) AND a.answered_at >= #{fromDate} "
            + "GROUP BY DATE(a.answered_at) "
            + "ORDER BY statDate")
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    List<TrendPointVO> trend(@Param("userId") Long userId,
                             // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                             @Param("fromDate") LocalDate fromDate,
                             // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                             @Param("courseId") Long courseId);

    /** 月历：只返回有作答的日期，空日期由前端补格。 */
    // [注解] @Select：MyBatis 注解式 SQL：把查询绑定到 Mapper 方法；SQL 只访问当前服务自己的表，复杂 SQL 显式写出便于数据所有权和性能审计。
    @Select("SELECT DATE(a.answered_at) AS date, "
            + "       COUNT(*) AS reviewCount, "
            + "       SUM(CASE WHEN a.score >= 1 THEN 1 ELSE 0 END) AS correctCount, "
            + "       SUM(CASE WHEN a.score < 1 THEN 1 ELSE 0 END) AS wrongCount "
            + "FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId}) "
            + "AND a.answered_at >= #{from} AND a.answered_at < #{to} "
            + "GROUP BY DATE(a.answered_at) "
            + "ORDER BY date")
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    List<CalendarDayVO> calendar(@Param("userId") Long userId,
                                 // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                 @Param("from") LocalDateTime from,
                                 // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                 @Param("to") LocalDateTime to,
                                 // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                 @Param("courseId") Long courseId);

    /** 某一天的汇总（没有作答时 COUNT 仍返回一行 0）。 */
    // [注解] @Select：MyBatis 注解式 SQL：把查询绑定到 Mapper 方法；SQL 只访问当前服务自己的表，复杂 SQL 显式写出便于数据所有权和性能审计。
    @Select("SELECT #{date} AS date, "
            + "       COUNT(*) AS reviewCount, "
            + "       SUM(CASE WHEN a.score >= 1 THEN 1 ELSE 0 END) AS correctCount, "
            + "       SUM(CASE WHEN a.score < 1 THEN 1 ELSE 0 END) AS wrongCount, "
            + "       COALESCE(SUM(a.cost_ms), 0) AS totalCostMs "
            + "FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId}) "
            + "AND DATE(a.answered_at) = #{date}")
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    DailyStatsVO dailySummary(@Param("userId") Long userId,
                              // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                              @Param("date") LocalDate date,
                              // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                              @Param("courseId") Long courseId);

    /** 某一天全部作答，带题目展开所需字段。 */
    // [注解] @Select：MyBatis 注解式 SQL：把查询绑定到 Mapper 方法；SQL 只访问当前服务自己的表，复杂 SQL 显式写出便于数据所有权和性能审计。
    @Select("SELECT a.id AS attemptId, a.question_id AS questionId, q.stem, q.type, "
            + "       q.options, q.answer, q.analysis, a.score, a.cost_ms AS costMs, "
            + "       a.answered_at AS answeredAt "
            + "FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId}) "
            + "AND DATE(a.answered_at) = #{date} "
            + "ORDER BY a.answered_at DESC, a.id DESC")
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    List<DailyQuestionRow> dailyQuestions(@Param("userId") Long userId,
                                           // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                           @Param("date") LocalDate date,
                                           // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                           @Param("courseId") Long courseId);
}
