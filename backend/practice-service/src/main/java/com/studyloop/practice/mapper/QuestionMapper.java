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
// [注解] @Mapper：MyBatis-Plus Mapper 接口：由 MyBatis 生成代理，是当前服务访问自己数据库的持久层边界；Service 通过它读写本服务表，服务之间不能互相访问数据库。
@Mapper
public interface QuestionMapper extends BaseMapper<Question> {

    /**
     * 错题本。
     * date 为空：每道题只看最后一次作答，最后一次仍不是满分才算错题。
     * date 非空：那天有过错误作答的题（同题多次错误去重），用于日历按天进入。
     */
    // [注解] @Select：MyBatis 注解式 SQL：把查询绑定到 Mapper 方法；SQL 只访问当前服务自己的表，复杂 SQL 显式写出便于数据所有权和性能审计。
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
                    LEFT JOIN (
                        SELECT question_id, score,
                               ROW_NUMBER() OVER (PARTITION BY question_id ORDER BY answered_at DESC, id DESC) AS rn
                        FROM attempt
                        WHERE user_id = #{userId}
                    ) b ON b.question_id = q.id AND b.rn = 2
                    WHERE a.score &lt; 1
                </otherwise>
            </choose>
            <if test="date == null">AND</if>
            <if test="date != null">WHERE</if>
            q.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED'
            <if test="courseId != null">AND q.course_id = #{courseId}</if>
            <if test="chapterId != null">AND q.chapter_id = #{chapterId}</if>
            <if test="knowledgeId != null">
                AND (q.knowledge_id = #{knowledgeId} OR EXISTS (
                    SELECT 1 FROM question_knowledge qk
                    WHERE qk.question_id = q.id AND qk.knowledge_id = #{knowledgeId}
                ))
            </if>
            <if test="type != null">AND q.type = #{type}</if>
            ORDER BY q.updated_at DESC, q.id DESC
            <if test="limit != null">LIMIT #{limit} OFFSET #{offset}</if>
            </script>
            """)
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    List<Question> selectWrongBook(@Param("userId") Long userId,
                                   // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                   @Param("courseId") Long courseId,
                                   // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                   @Param("chapterId") Long chapterId,
                                   // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                   @Param("date") java.time.LocalDate date,
                                   // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                   @Param("knowledgeId") Long knowledgeId,
                                   // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                   @Param("type") String type,
                                   // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                   @Param("limit") Integer limit,
                                   // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                                   @Param("offset") Integer offset);

    /** 错题分页总数，条件与 selectWrongBook 保持一致 */
    // [注解] @Select：MyBatis 注解式 SQL：把查询绑定到 Mapper 方法；SQL 只访问当前服务自己的表，复杂 SQL 显式写出便于数据所有权和性能审计。
    @Select("""
            <script>
            SELECT COUNT(*) FROM (
                SELECT q.id FROM question q
                <choose>
                    <when test="date != null">
                        JOIN (
                            SELECT DISTINCT question_id
                            FROM attempt
                            WHERE user_id = #{userId} AND score &lt; 1 AND DATE(answered_at) = #{date}
                        ) a ON a.question_id = q.id
                    </when>
                    <otherwise>
                        JOIN (
                            SELECT question_id, score,
                                   ROW_NUMBER() OVER (PARTITION BY question_id ORDER BY answered_at DESC, id DESC) AS rn
                            FROM attempt
                            WHERE user_id = #{userId}
                        ) a ON a.question_id = q.id AND a.rn = 1
                        LEFT JOIN (
                            SELECT question_id, score,
                                   ROW_NUMBER() OVER (PARTITION BY question_id ORDER BY answered_at DESC, id DESC) AS rn
                            FROM attempt
                            WHERE user_id = #{userId}
                        ) b ON b.question_id = q.id AND b.rn = 2
                        WHERE a.score &lt; 1
                    </otherwise>
                </choose>
                <if test="date == null">AND</if>
                <if test="date != null">WHERE</if>
                q.user_id = #{userId} AND q.deleted = 0 AND q.review_status = 'ACCEPTED'
                <if test="courseId != null">AND q.course_id = #{courseId}</if>
                <if test="chapterId != null">AND q.chapter_id = #{chapterId}</if>
                <if test="knowledgeId != null">
                    AND (q.knowledge_id = #{knowledgeId} OR EXISTS (
                        SELECT 1 FROM question_knowledge qk
                        WHERE qk.question_id = q.id AND qk.knowledge_id = #{knowledgeId}
                    ))
                </if>
                <if test="type != null">AND q.type = #{type}</if>
            ) t
            </script>
            """)
    // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
    long countWrongBook(@Param("userId") Long userId,
                        // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                        @Param("courseId") Long courseId,
                        // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                        @Param("chapterId") Long chapterId,
                        // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                        @Param("date") java.time.LocalDate date,
                        // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                        @Param("knowledgeId") Long knowledgeId,
                        // [注解] @Param：MyBatis 参数名绑定：让 XML 或注解 SQL 里的 #{name} 对应到方法参数，不依赖 arg0/param1；Mapper 只在当前服务 schema 内查询，不跨服务读库。
                        @Param("type") String type);
}
