package com.studyloop.contract;

/** 知识点证据摘要：knowledgeId + 页码 + 原文 + 信号。 */
public record KnowledgeEvidence(
        Long knowledgeId,
        Long materialId,
        Integer pageNo,
        String quote,
        String signalType,
        Double weight,
        String pageText
) {
}
