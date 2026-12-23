package com.studyloop.contract;

import java.util.List;

/** 归并后的章节主题；memberIds 保留原始知识点映射。 */
public record KnowledgeTopicSummary(
        Long id,
        Long chapterId,
        String name,
        String summary,
        Integer importance,
        List<Long> memberIds
) {
}
