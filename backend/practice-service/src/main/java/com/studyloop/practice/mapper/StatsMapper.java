package com.studyloop.practice.mapper;

import com.studyloop.practice.vo.DayWrongQuestionVO;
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
 */
@Mapper
public interface StatsMapper {

    @Select("SELECT COUNT(*) FROM question WHERE user_id = #{userId} AND deleted = 0 AND review_status = 'ACCEPTED'")
    long countQuestions(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM attempt a JOIN question q ON q.id = a.question_id WHERE a.user_id = #{userId} AND q.review_status = 'ACCEPTED' AND a.answered_at >= CURDATE()")
    long countReviewedToday(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM attempt a JOIN question q ON q.id = a.question_id WHERE a.user_id = #{userId} AND q.review_status = 'ACCEPTED'")
    long countAllReviews(@Param("userId") Long userId);

    /** 最近作答过的日期，倒序，最多取 400 天够用了 */
    @Select("SELECT DISTINCT DATE(answered_at) AS d FROM attempt "
            + "WHERE user_id = #{userId} ORDER BY d DESC LIMIT 400")
    List<LocalDate> recentReviewDates(@Param("userId") Long userId);

    /**
     * 薄弱章节：得分低于 1 的次数占该章总作答次数的比例。
     * question 和 attempt 都在 study_review 里，可以放心 JOIN。
     */
    @Select("SELECT q.chapter_id AS chapterId, "
            + "       SUM(CASE WHEN a.score < 1 THEN 1 ELSE 0 END) AS wrongCount, "
            + "       COUNT(*) AS totalCount "
            + "FROM attempt a "
            + "JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.chapter_id IS NOT NULL AND q.deleted = 0 AND q.review_status = 'ACCEPTED' "
            + "GROUP BY q.chapter_id "
            + "ORDER BY wrongCount DESC "
            + "LIMIT 5")
    List<WeakChapterVO> weakChapters(@Param("userId") Long userId);

    /** 按天汇总作答量，fromDate 由 Java 算好再传进来 */
    @Select("SELECT DATE(answered_at) AS statDate, "
            + "       COUNT(*) AS reviewCount, "
            + "       SUM(CASE WHEN a.score >= 1 THEN 1 ELSE 0 END) AS correctCount "
            + "FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.review_status = 'ACCEPTED' AND a.answered_at >= #{fromDate} "
            + "GROUP BY DATE(a.answered_at) "
            + "ORDER BY statDate")
    List<TrendPointVO> trend(@Param("userId") Long userId, @Param("fromDate") LocalDate fromDate);

    /** 日历：按天汇总区间内的作答（左闭右开） */
    @Select("SELECT DATE(a.answered_at) AS statDate, "
            + "       COUNT(*) AS reviewCount, "
            + "       SUM(CASE WHEN a.score >= 1 THEN 1 ELSE 0 END) AS correctCount "
            + "FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.review_status = 'ACCEPTED' AND q.deleted = 0 "
            + "AND a.answered_at >= #{fromTime} AND a.answered_at < #{toTime} "
            + "GROUP BY DATE(a.answered_at) "
            + "ORDER BY statDate")
    List<TrendPointVO> calendar(@Param("userId") Long userId,
                                @Param("fromTime") LocalDateTime fromTime,
                                @Param("toTime") LocalDateTime toTime);

    /** 区间内的错题流水，按作答时间倒序；同一题一天内多次做错由业务层去重 */
    @Select("SELECT a.question_id AS questionId, q.course_id AS courseId, q.chapter_id AS chapterId, "
            + "       q.knowledge_id AS knowledgeId, q.type AS type, q.stem AS stem, "
            + "       a.score AS score, a.answered_at AS answeredAt "
            + "FROM attempt a JOIN question q ON q.id = a.question_id "
            + "WHERE a.user_id = #{userId} AND q.review_status = 'ACCEPTED' AND q.deleted = 0 "
            + "AND a.answered_at >= #{fromTime} AND a.answered_at < #{toTime} AND a.score < 1 "
            + "ORDER BY a.answered_at DESC")
    List<DayWrongQuestionVO> wrongQuestions(@Param("userId") Long userId,
                                            @Param("fromTime") LocalDateTime fromTime,
                                            @Param("toTime") LocalDateTime toTime);
}
