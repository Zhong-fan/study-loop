package com.studyloop.content.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 课程考核方案：期末占比、成绩组成、题型分值，来源可以是 PPT 或默认值 */
@Data
@TableName("course_assessment")
public class CourseAssessment {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long courseId;

    private Long userId;

    /** 结构化 JSON：components / finalExam / questionTypes */
    private String schemeJson;

    /** PPT / DEFAULT */
    private String sourceType;

    private Long sourceMaterialId;

    private Integer sourcePage;

    private String quote;

    private BigDecimal confidence;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
