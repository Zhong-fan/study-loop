package com.studyloop.ai.service;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

/** 教材页面结构识别：页首文本 → 章节边界。 */
public interface ChapterSplitService {

    JsonNode split(Map<String, Object> body);
}
