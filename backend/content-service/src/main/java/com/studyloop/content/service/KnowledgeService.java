package com.studyloop.content.service;

import com.studyloop.content.dto.KnowledgeRequest;
import com.studyloop.content.vo.KnowledgeVO;

import java.util.List;

public interface KnowledgeService {

    List<KnowledgeVO> listByChapter(Long chapterId);

    List<KnowledgeVO> listByCourse(Long courseId);

    Long create(Long courseId, KnowledgeRequest request);

    void update(Long id, KnowledgeRequest request);

    void delete(Long id);

    /** 给覆盖统计用：某门课有多少个知识点 */
    long countByCourse(Long courseId);

    /** 当前用户全部课程的知识点总数 */
    long countAllForCurrentUser();

    /** 某门课全部知识点的证据 */
    java.util.List<com.studyloop.content.vo.KnowledgeEvidenceVO> evidenceByCourse(Long courseId);

    /** 按证据算加权的知识点列表，预测卷用 */
    java.util.List<com.studyloop.content.vo.WeightedKnowledgeVO> weightedByCourse(Long courseId);

    /**
     * 复习大纲范围：有复习提纲时优先交给复习提纲，否则用教学大纲。
     * 返回 hasOutline / outlineType / materialIds / knowledgeIds / chapterIds，供后台出题计划自动收窄范围。
     */
    java.util.Map<String, Object> outlineScope(Long courseId);

    /**
     * 老师内容范围：老师提供（含明确标记的历史数据）和复习大纲/教学大纲。
     * 返回老师知识点与章节，列表顺序按 大纲 > 作业/实验 > PPT/教材 排列，供后台计划与出题使用。
     */
    java.util.Map<String, Object> teacherScope(Long courseId);
}
