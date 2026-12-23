package com.studyloop.content.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.studyloop.content.entity.Course;
import org.apache.ibatis.annotations.Mapper;

/**
 * 课程表的数据访问。
 * <p>
 * 继承 BaseMapper 后，增删改查和分页都由 MyBatis-Plus 提供，
 * 只有写复杂 SQL 时才需要自己加方法（用 @Select 注解或 XML）。
 */
// [注解] @Mapper：MyBatis-Plus Mapper 接口：由 MyBatis 生成代理，是当前服务访问自己数据库的持久层边界；Service 通过它读写本服务表，服务之间不能互相访问数据库。
@Mapper
public interface CourseMapper extends BaseMapper<Course> {
}
