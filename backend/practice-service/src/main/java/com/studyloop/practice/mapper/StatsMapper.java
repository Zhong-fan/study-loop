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
@Mapper
public interface StatsMapper {

    @Select("SELECT COUNT(*) FROM question q WHERE q.user_id = #{userId} AND q.deleted = 0 "
            + "AND q.review_status = 'ACCEPTED' AND (#{courseId} IS NULL OR q.course_id = #{courseId})")
    long countQuestions(@Param("userId") Long userId, @Param("courseId") Long courseId);

    @Select("SELECT COUNT(*) FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId}) AND a.answered_at >= CURDATE()")
    long countReviewedToday(@Param("userId") Long userId, @Param("courseId") Long courseId);

    @Select("SELECT COUNT(*) FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId})")
    long countAllReviews(@Param("userId") Long userId, @Param("courseId") Long courseId);

    /** 最近作答过的日期，倒序，最多取 400 天够用了 */
    @Select("SELECT DISTINCT DATE(a.answered_at) AS d FROM attempt a "
            + "JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId}) "
            + "ORDER BY d DESC LIMIT 400")
    List<LocalDate> recentReviewDates(@Param("userId") Long userId, @Param("courseId") Long courseId);

    /**
     * 薄弱章节：得分低于 1 的次数占该章总作答次数的比例。
     * question 和 attempt 都在 study_review 里，可以放心 JOIN。
     */
    @Select("SELECT q.chapter_id AS chapterId, "
            + "       SUM(CASE WHEN a.score < 1 THEN 1 ELSE 0 END) AS wrongCount, "
            + "       COUNT(*) AS totalCount "
            + "FROM attempt a "
            + "JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.chapter_id IS NOT NULL AND q.deleted = 0 "
            + "AND q.review_status = 'ACCEPTED' AND (#{courseId} IS NULL OR q.course_id = #{courseId}) "
            + "GROUP BY q.chapter_id "
            + "ORDER BY wrongCount DESC "
            + "LIMIT 5")
    List<WeakChapterVO> weakChapters(@Param("userId") Long userId, @Param("courseId") Long courseId);

    /** 按天汇总作答量，fromDate 由 Java 算好再传进来 */
    @Select("SELECT DATE(a.answered_at) AS statDate, "
            + "       COUNT(*) AS reviewCount, "
            + "       SUM(CASE WHEN a.score >= 1 THEN 1 ELSE 0 END) AS correctCount "
            + "FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId}) AND a.answered_at >= #{fromDate} "
            + "GROUP BY DATE(a.answered_at) "
            + "ORDER BY statDate")
    List<TrendPointVO> trend(@Param("userId") Long userId,
                             @Param("fromDate") LocalDate fromDate,
                             @Param("courseId") Long courseId);

    /** 月历：只返回有作答的日期，空日期由前端补格。 */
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
    List<CalendarDayVO> calendar(@Param("userId") Long userId,
                                 @Param("from") LocalDateTime from,
                                 @Param("to") LocalDateTime to,
                                 @Param("courseId") Long courseId);

    /** 某一天的汇总（没有作答时 COUNT 仍返回一行 0）。 */
    @Select("SELECT #{date} AS date, "
            + "       COUNT(*) AS reviewCount, "
            + "       SUM(CASE WHEN a.score >= 1 THEN 1 ELSE 0 END) AS correctCount, "
            + "       SUM(CASE WHEN a.score < 1 THEN 1 ELSE 0 END) AS wrongCount, "
            + "       COALESCE(SUM(a.cost_ms), 0) AS totalCostMs "
            + "FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId}) "
            + "AND DATE(a.answered_at) = #{date}")
    DailyStatsVO dailySummary(@Param("userId") Long userId,
                              @Param("date") LocalDate date,
                              @Param("courseId") Long courseId);

    /** 某一天全部作答，带题目展开所需字段。 */
    @Select("SELECT a.id AS attemptId, a.question_id AS questionId, q.stem, q.type, "
            + "       q.options, q.answer, q.analysis, a.score, a.cost_ms AS costMs, "
            + "       a.answered_at AS answeredAt "
            + "FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "AND (#{courseId} IS NULL OR q.course_id = #{courseId}) "
            + "AND DATE(a.answered_at) = #{date} "
            + "ORDER BY a.answered_at DESC, a.id DESC")
    List<DailyQuestionRow> dailyQuestions(@Param("userId") Long userId,
                                           @Param("date") LocalDate date,
                                           @Param("courseId") Long courseId);
}
