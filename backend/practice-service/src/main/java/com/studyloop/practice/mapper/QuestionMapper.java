package com.studyloop.practice.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.studyloop.practice.entity.Question;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 题目表的数据访问。
 */
@Mapper
public interface QuestionMapper extends BaseMapper<Question> {

    /**
     * 错题本。
     * date 为空：每道题只看最后一次作答，最后一次仍不是满分才算错题。
     * date 非空：那天有过错误作答的题（同题多次错误去重），用于日历按天进入。
     */
    @Select("""
            <script>
            <choose>
                <when test="date != null">
                    SELECT q.* FROM question q
                    JOIN (
                        SELECT DISTINCT question_id
                        FROM attempt
                        WHERE user_id = #{userId} AND score &lt; 1 AND DATE(answered_at) = #{date}
                    ) a ON a.question_id = q.id
                </when>
                <otherwise>
                    SELECT q.* FROM question q
                    JOIN (
                        SELECT question_id, score,
                               ROW_NUMBER() OVER (PARTITION BY question_id ORDER BY answered_at DESC, id DESC) AS rn
                        FROM attempt
                        WHERE user_id = #{userId}
                    ) a ON a.question_id = q.id AND a.rn = 1
                    WHERE a.score &lt; 1
                </otherwise>
            </choose>
            <if test="date == null">AND</if>
            <if test="date != null">WHERE</if>
            q.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED'
            <if test="courseId != null">AND q.course_id = #{courseId}</if>
            <if test="chapterId != null">AND q.chapter_id = #{chapterId}</if>
            ORDER BY q.updated_at DESC
            LIMIT 200
            </script>
            """)
    List<Question> selectWrongBook(@Param("userId") Long userId,
                                   @Param("courseId") Long courseId,
                                   @Param("chapterId") Long chapterId,
                                   @Param("date") java.time.LocalDate date);
}
