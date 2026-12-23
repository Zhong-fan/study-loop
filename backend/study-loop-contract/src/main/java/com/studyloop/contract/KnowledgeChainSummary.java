package com.studyloop.contract;

import java.util.List;

/** 章节知识串（CHAIN）或单点知识（POINT）。 */
public record KnowledgeChainSummary(
        Long id,
        Long chapterId,
        String name,
        String kind,
        String coreQuestion,
        String summary,
        Integer stepCount,
        List<Long> topicIds,
        List<Long> knowledgeIds,
        List<KnowledgeChainStepSummary> steps
) {
}