package com.studyloop.content.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.studyloop.content.entity.MaterialPage;
import org.apache.ibatis.annotations.Mapper;

/**
 * 资料页文本的数据访问。
 */
// [注解] @Mapper：MyBatis-Plus Mapper 接口：由 MyBatis 生成代理，是当前服务访问自己数据库的持久层边界；Service 通过它读写本服务表，服务之间不能互相访问数据库。
@Mapper
public interface MaterialPageMapper extends BaseMapper<MaterialPage> {
}
