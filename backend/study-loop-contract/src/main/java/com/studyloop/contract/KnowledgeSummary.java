package com.studyloop.contract;

/**
 * content-service 返回给 practice-service 的知识点摘要。
 * <p>
 * 只包含组卷/出题需要的最小字段，避免跨服务传 Entity。
 */
public record KnowledgeSummary(
        Long id,
        Long courseId,
        Long chapterId,
        String name,
        String type,
        Integer importance,
        Integer pageNo,
        Long materialId
) {
}
