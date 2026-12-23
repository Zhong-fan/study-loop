package com.studyloop.contract;

/**
 * content-service 返回给 practice-service 的章节摘要。
 */
public record ChapterSummary(Long id, Long courseId, String title, Integer sort) {
}
